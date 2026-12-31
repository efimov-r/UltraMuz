/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.utils

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.blazify.innertube.models.SongItem
import com.blazify.music.ui.utils.resize
import com.blazify.music.db.MusicDatabase
import com.blazify.music.db.entities.AlbumEntity
import com.blazify.music.db.entities.ArtistEntity
import com.blazify.music.db.entities.SongAlbumMap
import com.blazify.music.db.entities.SongArtistMap
import com.blazify.music.db.entities.SongEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.coroutines.resume
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import com.blazify.music.constants.LocalMusicMinSizeKey
import com.blazify.music.constants.LocalMusicMinDurationKey
import com.blazify.music.db.entities.Song

/**
 * The music already on the phone.
 *
 * Folders are remembered rather than copied: pointing Blazify at a music
 * library and then finding a second copy of it inside the app would be both
 * surprising and expensive. What is stored is a row per track saying where the
 * file is, so the library fills instantly and the disk is only re-read when
 * asked.
 *
 * A local song is an ordinary [SongEntity] whose id carries a marker and whose
 * [SongEntity.localPath] holds its content URI. Everything downstream — the
 * queue, the mini player, the equalizer, liking, play counts — treats it
 * exactly like anything streamed, because as far as those are concerned it is
 * just another song.
 */
@Singleton
class LocalMusic
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
) {
    companion object {
        const val SONG_PREFIX = "local:"
        const val ARTIST_PREFIX = "local-artist:"
        const val ALBUM_PREFIX = "local-album:"

        /**
         * Folders, not records. A file with no album tag is filed by Android under the name of the
         * folder it sits in, so a phone's untagged downloads became one big album called
         * "Download" and topped Wrapped's albums. Lower case, matched whole.
         */
        val NOT_ALBUMS =
            setOf(
                "download", "downloads", "music", "audio", "audios", "songs", "my music", "media",
                "recordings", "recorder", "sound recorder", "voice recorder", "call recordings",
                "ringtones", "notifications", "alarms", "podcasts", "audiobooks", "documents",
                "bluetooth", "sounds", "whatsapp audio", "telegram audio", "telegram", "snaptube",
                "vidmate", "sdcard", "0", "emulated", "storage", "internal storage",
            )

        /** True when a local album is really just the name of a folder (see [NOT_ALBUMS]). */
        fun isFolderAlbum(
            id: String,
            title: String,
        ) = id.startsWith(ALBUM_PREFIX) && title.trim().lowercase() in NOT_ALBUMS

        /** Album art has lived at this address since long before MediaStore grew a thumbnail API. */
        private val ALBUM_ART = Uri.parse("content://media/external/audio/albumart")

        /**
         * Names the download sites stamp onto the files they hand out. Matched
         * whole, never as a fragment: "Pagal" on its own is a real song title.
         */
        private val DOWNLOAD_SITES =
            listOf(
                "pagalnew", "pagalworld", "pagalsongs", "pagalfree", "paglasongs",
                "songspk", "songs\\.pk", "djpunjab", "djjohal", "djmaza", "mr-?jatt",
                "webmusic", "wapking", "masstamilan", "pendujatt", "riskyjatt",
                "downloadming", "sensongsmp3", "likewap", "naasongs", "isongs",
                "bestwap", "freshmaza", "raagsong", "mymp3song", "songsmp3",
                "mp3juices", "musicpleer", "mp3\\.pm", "mp3pm", "y2mate", "ytmp3", "tubidy",
            ).joinToString("|")

        /**
         * Kinds of file whose tags Android does not read, though it plays them: it calls such a
         * file by its name and the folder it is in, whatever is written inside.
         */
        private val TAGS_ANDROID_MISSES = setOf("wav", "aac", "amr")

        /** Long enough for Android to read one file again, which takes it a few hundredths of a second. */
        private const val RESCAN_TIMEOUT_MS = 3000L

        private const val LOOKUP_PAUSE_MS = 1000L
        private const val MAX_FAILED_LOOKUPS = 3

        /** Where songs are looked up online, whatever happens to the screen that asked. */
        private val lookups = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** The last scan's. A new scan starts over with what is still missing. */
        @Volatile
        private var lookup: Job? = null

        fun isLocal(id: String) = id.startsWith(SONG_PREFIX)

        /**
         * Files downloaded from the web arrive named like
         * `Sweety_Tera_Drama(128k).mp3`, and MediaStore takes that as the title.
         * Lyrics and artwork are both matched on the title, so the underscores
         * alone are enough to make every lookup miss.
         */
        internal fun titleFromFileName(raw: String): String {
            var t = raw.replace(Regex("(\\.(mp3|m4a|aac|flac|ogg|opus|wav|wma|vm))+$", RegexOption.IGNORE_CASE), "")
            t = t.replace('_', ' ')
            // Whole words only: a bare "k" anywhere in the brackets used to be enough, and took
            // "(Kygo Remix)" and "(Live in New York)" off the title with it.
            t = t.replace(Regex("\\s*[(\\[][^)\\]]*\\b(?:\\d+\\s?k(?:bps)?|kbps|\\d+\\s?bit|hq|hd|official|audio|video|lyrics?)\\b[^)\\]]*[)\\]]", RegexOption.IGNORE_CASE), " ")
            t = t.replace(Regex("\\s*\\b\\d{2,3}\\s?kbps\\b", RegexOption.IGNORE_CASE), " ")
            return withoutSiteNames(t).ifBlank { raw }
        }

        /**
         * Songs downloaded from the usual sites arrive stamped with the site's
         * name — "Fake A Smile - PagalNew", "Perfect (mp3.pm)". It is not part
         * of the song, it looks wrong in the list, and it is also what stops
         * the cover lookup from recognising the track. This is all that goes from
         * a title written in the file: the rest of it was put there on purpose.
         */
        internal fun withoutSiteNames(raw: String): String {
            var t = raw.replace(
                Regex("\\s*[(\\[][^)\\]]*(?:$DOWNLOAD_SITES|\\.(?:com|net|in|pm|info|me|co|org|cc|to|ws))[^)\\]]*[)\\]]", RegexOption.IGNORE_CASE),
                " ",
            )
            t = t.replace(
                Regex("\\s*[-\u2013\u2014|~]+\\s*(?:www\\.)?(?:$DOWNLOAD_SITES)[a-z0-9.\\-]*\\s*$", RegexOption.IGNORE_CASE),
                "",
            )
            t = t.replace(Regex("\\b(?:www\\.)?[a-z0-9-]{2,}\\.(?:com|net|in|pm|info|me|co|org|cc|to|ws)\\b", RegexOption.IGNORE_CASE), " ")
            t = t.replace(Regex("\\s{2,}"), " ").trim(' ', '-', '\u2013', '\u2014', '_')
            return t.ifBlank { raw }
        }

        /** The one permission that matters, which Android 13 split out by media type. */
        val permission: String
            get() =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Manifest.permission.READ_MEDIA_AUDIO
                } else {
                    Manifest.permission.READ_EXTERNAL_STORAGE
                }

        fun hasPermission(context: Context) =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

        /**
         * Whether Android would still show its prompt after a refusal. Only
         * means something right after one: before the first request it says no
         * as well.
         */
        fun canAskAgain(activity: Activity?) =
            activity != null && ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)

        /** Send somebody to the app's page in the system settings, where the permission can still be granted. */
        fun openPermissionSettings(context: Context) {
            val intent =
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
                .onFailure { Timber.tag("LocalMusic").w(it, "The app's settings page would not open") }
        }
    }

    /**
     * Changes a song's file itself, name and tags, and shows the result straight away, rather than
     * making someone rescan to see the name they just typed. Other apps see it as well.
     *
     * Android has to have allowed it first, see [LocalFileTags.permissionToWrite]. Goes on to the
     * end even when the menu it was started from is closed: half a file is no use to anybody.
     */
    suspend fun changeFile(
        songId: String,
        changes: FileChanges,
    ): FileChangeResult =
        withContext(NonCancellable + Dispatchers.IO) {
            val before = database.getSongByIdBlocking(songId) ?: return@withContext FileChangeResult.FAILED
            val uri = before.song.localPath?.toUri() ?: return@withContext FileChangeResult.FAILED
            val result = LocalFileTags.write(context, uri, changes)
            awaitRescan(uri)

            // Not there any more: whatever was written, this song has not been changed.
            val track = read(onlyId = ContentUris.parseId(uri)).firstOrNull() ?: return@withContext FileChangeResult.FAILED
            // Android files a song with no album under the folder it sits in. The scan decides which
            // folders pass for an album by all the songs in them, so what it said about this one
            // stands, unless the album has just been taken out by hand.
            val tags = LocalFileTags.read(context, uri)
            val folderAlbum =
                tags != null && tags.album == null && (changes.album != null || before.song.albumId == null)
            val albumCover = track.album?.id?.takeIf { tags?.album != null }?.let(database::localAlbumCover)
            if (changes.artist?.isBlank() == true) database.clearSongArtists(songId)
            store(
                track = if (folderAlbum) track.withoutAlbum() else track.withCover(albumCover),
                // An album taken out by hand does not come back as the one found online.
                before = if (changes.album == null) before else before.copy(song = before.song.copy(albumName = null)),
            )
            runCatching { database.deleteEmptyLocalAlbums() }
            // What has just been taken out by hand is not put straight back.
            if (changes.artist?.isBlank() != true && changes.album?.isBlank() != true) {
                lookups.launch { runCatching { refreshDetails(songId) } }
            }
            result
        }

    /** Waits until Android has read a changed file again, so that what it says is the new state. */
    private suspend fun awaitRescan(uri: Uri) {
        val path =
            context.contentResolver
                .query(uri, arrayOf(MediaStore.Audio.Media.DATA), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
                ?: return
        withTimeoutOrNull(RESCAN_TIMEOUT_MS) {
            suspendCancellableCoroutine { waiting ->
                MediaScannerConnection.scanFile(context, arrayOf(path), null) { _, _ ->
                    if (waiting.isActive) waiting.resume(Unit)
                }
            }
        }
    }

    /**
     * Re-reads the device and brings the database in line with it.
     *
     * [folders] limits the scan to files under those directories. An empty set
     * means everything MediaStore considers music, which is the sensible
     * default before anyone has expressed a preference.
     *
     * Returns how many tracks are now on file, or null if permission is missing.
     */
    suspend fun scan(folders: Set<String> = emptySet()): Int? =
        withContext(Dispatchers.IO) {
            if (!hasPermission(context)) return@withContext null

            val prefs = context.dataStore.data.first()
            val found =
                read(
                    folders = folders,
                    minDurationSeconds = prefs[LocalMusicMinDurationKey] ?: 0,
                    minSizeKb = prefs[LocalMusicMinSizeKey] ?: 0,
                )
            val seen = found.map { it.song.id }.toSet()

            // Anything that was here last time and is not here now has been
            // deleted or moved off the device, so it should not linger in the
            // library pretending to be playable.
            database.localSongIds().filterNot { it in seen }.forEach { gone ->
                runCatching { database.deleteLocalSong(gone) }
                    .onFailure { Timber.tag("LocalMusic").w(it, "could not remove $gone") }
            }

            // Written straight through rather than through database.query{},
            // which hands the work to a background executor and returns before
            // any of it has happened. The artwork pass below reads these rows
            // back, so it has to be able to see them.
            val before = database.localSongsBlocking().associateBy { it.id }
            found.forEach { store(it, before[it.song.id]) }
            // Folder "albums" left with no songs (see NOT_ALBUMS) go from the library too.
            runCatching { database.deleteEmptyLocalAlbums() }

            Timber.tag("LocalMusic").i("scan found ${found.size} tracks")

            // Files that say everything themselves, and those looked up before, are already
            // done. The rest is the only part of this that touches the network at all. It goes
            // on by itself: tied to the screen the scan was started from, it stopped as soon as
            // somebody left, and most of a large library never got its covers.
            lookup?.cancel()
            lookup =
                lookups.launch {
                    runCatching { fetchMissingDetails() }
                        .onFailure { Timber.tag("LocalMusic").w(it, "artwork lookup stopped") }
                }

            found.size
        }

    /**
     * Writes what the file says over the song as it was [before]. What was found online stays
     * where the file is silent, as long as it is still the same song: wiped by each scan, the
     * covers had to be looked up again, and without a connection they were simply gone.
     */
    private fun store(
        track: Track,
        before: Song?,
    ) {
        val artistBefore = before?.artists?.firstOrNull()?.name
        val sameSong =
            before != null &&
                LocalSongSearch.isSameSong(track.song.title, track.artist?.name ?: artistBefore, before.song.title, artistBefore)
        val found = before?.song?.takeIf { sameSong }

        database.insert(track.song)
        // A rescan should pick up a retagged file, and insert alone
        // ignores conflicts, so the row is refreshed explicitly.
        database.updateLocalSong(
            id = track.song.id,
            title = track.song.title,
            duration = track.song.duration,
            thumbnailUrl = track.song.thumbnailUrl ?: found?.thumbnailUrl?.takeIf { it.startsWith("http") },
            albumId = track.song.albumId,
            // One with an id was the file's own, and the file no longer names it.
            albumName = track.song.albumName ?: found?.albumName?.takeIf { found.albumId == null },
            localPath = track.song.localPath,
        )
        // The artist and the album a retagged file named before go, or it would be by both.
        track.artist?.let {
            database.insert(it)
            database.insert(SongArtistMap(songId = track.song.id, artistId = it.id, position = 0))
            database.deleteOtherSongArtists(track.song.id, it.id)
        } ?: run { if (!sameSong) database.clearSongArtists(track.song.id) }
        track.album?.let {
            database.insert(it)
            database.insert(SongAlbumMap(songId = track.song.id, albumId = it.id, index = 0))
            database.deleteOtherLocalSongAlbums(track.song.id, it.id)
        } ?: database.clearLocalSongAlbum(track.song.id)
    }

    /**
     * Fills in what the files did not carry: a cover, an artist, an album.
     *
     * Only songs that miss one of them are looked up, and only what is missing
     * is taken. A result is accepted when it is the same song by name as well as
     * by length, see [LocalSongSearch]: a confident wrong cover is worse than an
     * honest blank one.
     *
     * One at a time and unhurried: after a hundred quick searches Google took the
     * network for a robot and answered 403 to the next ones. When it does, or
     * there is no connection, the rest waits for the next scan.
     */
    private suspend fun fetchMissingDetails() {
        val needing = database.localSongsBlocking().filter(::missesSomething).map { it.id }
        var filled = 0
        var failedInARow = 0
        for (songId in needing) {
            fillIn(songId)
                .onSuccess {
                    failedInARow = 0
                    if (it) filled++
                }.onFailure {
                    Timber.tag("LocalMusic").w("no answer for $songId: ${it.javaClass.simpleName}")
                    failedInARow++
                }
            if (failedInARow == MAX_FAILED_LOOKUPS) break
            delay(LOOKUP_PAUSE_MS)
        }
        Timber.tag("LocalMusic").i("found $filled of ${needing.size} online")
    }

    private fun missesSomething(song: Song) =
        song.song.thumbnailUrl == null || song.artists.isEmpty() || song.song.albumName.isNullOrBlank()

    /** Whether the song was found, or a failure when the search did not answer. */
    private suspend fun fillIn(songId: String): Result<Boolean> {
        // As it is now: in a large library its turn comes minutes after the scan.
        val song = database.getSongByIdBlocking(songId)?.takeIf(::missesSomething) ?: return Result.success(false)
        return LocalSongSearch
            .find(song.song.title, song.artists.firstOrNull()?.name, song.song.duration)
            .mapCatching { match ->
                // Edited while the search was on its way, it is not the song that was looked for.
                if (match == null || database.getSongByIdBlocking(songId) != song) return@mapCatching false
                // Search results carry a thumbnail sized for a search result,
                // which is roughly 60px and looks it on a full player screen.
                // Everything else in the app asks for 1080 the same way.
                if (song.song.thumbnailUrl == null) database.updateLocalArtwork(song.id, match.thumbnail.resize(1080, 1080))
                attachArtistIfMissing(song, match)
                attachAlbumIfMissing(song, match)
                true
            }
    }

    /**
     * Give a song an artist when the file never said who it was.
     *
     * A file with no artist tag and no "Somebody - Song" in its name leaves a
     * blank line under the title, which reads as the app having failed rather
     * than the file being bare. The search that already found the cover knows
     * the answer, so it is taken from there.
     *
     * Never over anything already known: a guess is only better than nothing.
     */
    private fun attachArtistIfMissing(song: Song, match: SongItem) {
        if (song.artists.isNotEmpty()) return
        val name = match.artists.firstOrNull()?.name?.takeIf { it.isNotBlank() } ?: return
        runCatching {
            val artist =
                ArtistEntity(
                    id = ARTIST_PREFIX + "name-" + name.lowercase().hashCode(),
                    name = name,
                    isLocal = true,
                )
            database.insert(artist)
            database.insert(SongArtistMap(songId = song.id, artistId = artist.id, position = 0))
        }.onFailure { Timber.tag("LocalMusic").w(it, "could not attach artist for ${song.id}") }
    }

    /**
     * Give a song the record it came from when the file never said.
     *
     * Same rules as the artist above: only where the file is silent, and only
     * from the match that already agreed on the title and the length.
     */
    private fun attachAlbumIfMissing(song: Song, match: SongItem) {
        if (!song.song.albumName.isNullOrBlank()) return
        val name = match.album?.name?.takeIf { it.isNotBlank() } ?: return
        runCatching { database.updateLocalAlbumName(song.id, name) }
            .onFailure { Timber.tag("LocalMusic").w(it, "could not attach album for ${song.id}") }
    }

    /**
     * Look this one song up again, now that somebody has said what it is.
     *
     * Correcting a name is usually the only way a search could ever have found
     * the track, so the cover worth having only becomes reachable at the moment
     * the correction is made. Waiting for the next scan to notice would be a
     * strange thing to make somebody do.
     */
    private suspend fun refreshDetails(songId: String) {
        fillIn(songId)
    }

    /** A directory that actually contains music, and how much. */
    data class Folder(
        val path: String,
        val name: String,
        val count: Int,
    )

    /**
     * The folders music was found in, commonest first.
     *
     * Offered instead of the system folder picker on purpose. That returns a
     * document tree rather than a path, which is not what the scan filters on,
     * and it would happily let someone pick a folder with nothing in it. This
     * only ever offers places that already hold music, and can say how much.
     */
    suspend fun folders(): List<Folder> =
        withContext(Dispatchers.IO) {
            if (!hasPermission(context)) return@withContext emptyList()
            val counts = linkedMapOf<String, Int>()
            context.contentResolver
                .query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.Audio.Media.DATA),
                    "${MediaStore.Audio.Media.IS_MUSIC} != 0",
                    null,
                    null,
                )?.use { cursor ->
                    val col = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                    while (cursor.moveToNext()) {
                        val dir = cursor.getString(col)?.substringBeforeLast('/', "").orEmpty()
                        if (dir.isNotEmpty()) counts[dir] = (counts[dir] ?: 0) + 1
                    }
                }
            counts.entries
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .map { Folder(it.key, it.key.substringAfterLast('/'), it.value) }
        }

    private data class Track(
        val song: SongEntity,
        val artist: ArtistEntity?,
        val album: AlbumEntity?,
    ) {
        fun withoutAlbum() = copy(song = song.copy(albumId = null, albumName = null), album = null)

        /** With the album's [cover], unless the song has one already. */
        fun withCover(cover: String?) =
            if (cover == null || song.thumbnailUrl != null) {
                this
            } else {
                copy(song = song.copy(thumbnailUrl = cover), album = album?.copy(thumbnailUrl = cover))
            }
    }

    /** Every song on the phone the limits let through, or only the file [onlyId]. */
    private fun read(
        folders: Set<String> = emptySet(),
        minDurationSeconds: Int = 0,
        minSizeKb: Int = 0,
        onlyId: Long? = null,
    ): List<Track> {
        val projection =
            arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ARTIST_ID,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.YEAR,
                MediaStore.Audio.Media.DATE_MODIFIED,
                MediaStore.Audio.Media.DATA,
                MediaStore.Audio.Media.MIME_TYPE,
                MediaStore.Audio.Media.SIZE,
            )

        val tracks = mutableListOf<Track>()
        var skipped = 0
        // Albums whose name is just the folder the file sits in, checked once all files are read.
        val folderNamed = HashSet<String>()
        // Songs whose files name an album themselves.
        val namingAlbum = HashSet<String>()

        context.contentResolver
            .query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                // Ringtones, notification sounds and voice memos are audio but
                // nobody wants them turning up next to their albums.
                //
                // Format is checked as each row is read, below: the player has
                // a fixed set of decoders and a file it cannot open is worse
                // than a file it never listed. A library that appears in full
                // and plays nothing reads as a broken app.
                "${MediaStore.Audio.Media.IS_MUSIC} != 0" + onlyId?.let { " AND ${MediaStore.Audio.Media._ID} = $it" }.orEmpty(),
                null,
                "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC",
            )?.use { cursor ->
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val artistIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST_ID)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
                val modifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
                val pathCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)

                while (cursor.moveToNext()) {
                    val path = cursor.getString(pathCol)
                    if (folders.isNotEmpty() && folders.none { path != null && path.startsWith(it) }) continue

                    // A phone's music folder is also where voice notes, alarm
                    // tones and half-second message sounds end up, and
                    // MediaStore calls all of it music. Neither limit does
                    // anything until somebody sets it.
                    if (minDurationSeconds > 0) {
                        val seconds = cursor.getLong(durationCol) / 1000
                        if (seconds in 1 until minDurationSeconds.toLong()) {
                            skipped += 1
                            continue
                        }
                    }
                    if (minSizeKb > 0 && cursor.getLong(sizeCol) in 1 until minSizeKb.toLong() * 1024) {
                        skipped += 1
                        continue
                    }

                    // Skipped rather than listed and then refused at the tap of
                    // play. Windows Media, Monkey's Audio and the DSD formats
                    // are the common ones here: MediaStore calls them music
                    // because they are, and the player has no decoder for them.
                    val mime = cursor.getString(mimeCol)?.lowercase()
                    if (mime != null && !playable(mime, path)) {
                        skipped += 1
                        continue
                    }

                    val mediaId = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, mediaId)
                    val albumId = cursor.getLong(albumIdCol)
                    // Addresses are built with Uri.fromFile, not File.toURI.
                    // The two look alike and are not: File.toURI writes
                    // "file:/path" with one slash, which the image loader does
                    // not open, so a cover pulled out of a file's own tags was
                    // saved correctly and then never drawn — a blank square in
                    // the list and four blank squares on the library card.
                    //
                    // The file's own picture frame first, then its album's, below.
                    // A row is left with no picture at all rather than an address
                    // that will not open, so the app draws its placeholder
                    // instead of a black square.
                    val ownCover = embeddedArt(uri, SONG_PREFIX + mediaId)

                    val fileName = path?.let { File(it).nameWithoutExtension }
                    val androidMisses = path?.substringAfterLast('.', "")?.lowercase() in TAGS_ANDROID_MISSES
                    val ownTags = if (androidMisses) LocalFileTags.read(context, uri) else null

                    // A file with no title tag still has a name, and a name is
                    // more use than "<unknown>".
                    val androidTitle = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                    val taggedTitle = if (androidMisses) ownTags?.title else androidTitle?.takeIf { it != fileName }
                    val title =
                        taggedTitle?.let(::withoutSiteNames)
                            ?: titleFromFileName(fileName ?: androidTitle ?: continue)

                    // A file with no artist tag usually still says who it is,
                    // in the one place people have always written it: the file
                    // name, as "Somebody - The Song". Without this the row has
                    // a title and a blank line under it, which reads as the app
                    // having failed rather than the file being untagged.
                    val taggedArtist =
                        if (androidMisses) {
                            ownTags?.artist
                        } else {
                            cursor.getString(artistCol)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                        }
                    val artistName = taggedArtist ?: artistFromFileName(path)
                    val albumName =
                        if (androidMisses) {
                            ownTags?.album
                        } else {
                            cursor.getString(albumCol)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                        }
                    // Android's album id is the folder's when it has not read the tags, so an album
                    // read here goes by its name, as an artist read off the file name does below.
                    val albumKey =
                        ALBUM_PREFIX + if (androidMisses) "name-" + albumName?.lowercase().hashCode() else albumId.toString()
                    val folder = path?.let { File(it).parentFile?.name }
                    val likeFolder = !androidMisses && albumName != null && folder != null && albumName.equals(folder, ignoreCase = true)
                    if (likeFolder) folderNamed += albumKey

                    // MediaStore has one picture for all the files it put under a folder's name,
                    // taken from any of them: a file with no album was shown with the cover of the
                    // one next to it. So the album has to be one the file itself names.
                    val namesAlbum = albumName != null && (!likeFolder || LocalFileTags.read(context, uri)?.album != null)
                    if (namesAlbum) namingAlbum += SONG_PREFIX + mediaId
                    val artwork = ownCover ?: albumId.takeIf { namesAlbum && !androidMisses }?.let(::albumArtIfReadable)

                    tracks +=
                        Track(
                            song =
                                SongEntity(
                                    id = SONG_PREFIX + mediaId,
                                    title = title,
                                    duration = (cursor.getLong(durationCol) / 1000).toInt(),
                                    thumbnailUrl = artwork,
                                    albumId = albumName?.let { albumKey },
                                    albumName = albumName,
                                    year = cursor.getInt(yearCol).takeIf { it > 0 },
                                    dateModified = cursor.getLong(modifiedCol).asDateTime(),
                                    inLibrary = LocalDateTime.now(),
                                    isLocal = true,
                                    localPath = uri.toString(),
                                ),
                            artist =
                                artistName?.let {
                                    ArtistEntity(
                                        // A name read off the file name has no
                                        // MediaStore id behind it, so it is
                                        // keyed by the name itself — otherwise
                                        // every such song would be filed under
                                        // whatever artist id the untagged file
                                        // happened to be given, which is one
                                        // shared id for all of them.
                                        id =
                                            if (taggedArtist != null && !androidMisses) {
                                                ARTIST_PREFIX + cursor.getLong(artistIdCol)
                                            } else {
                                                ARTIST_PREFIX + "name-" + it.lowercase().hashCode()
                                            },
                                        name = it,
                                        isLocal = true,
                                    )
                                },
                            album =
                                albumName?.let {
                                    AlbumEntity(
                                        id = albumKey,
                                        title = it,
                                        year = cursor.getInt(yearCol).takeIf { y -> y > 0 },
                                        thumbnailUrl = artwork,
                                        songCount = 0,
                                        duration = 0,
                                        isLocal = true,
                                    )
                                },
                        )
                }
            }

        // MediaStore looks for an album's picture in one of its files only. When that one has none,
        // the others still may.
        val covers =
            tracks
                .filter { it.song.id in namingAlbum && it.song.thumbnailUrl?.startsWith("file:") == true }
                .associate { it.album?.id to it.song.thumbnailUrl }
        tracks.replaceAll { if (it.song.id in namingAlbum) it.withCover(covers[it.album?.id]) else it }

        // An "album" named after its folder is a folder when the name is a known one (Download,
        // Music…) or its songs are by three or more different artists: a real album rarely is.
        val notAlbums =
            folderNamed.filterTo(HashSet()) { id ->
                val group = tracks.filter { it.album?.id == id }
                val title = group.firstOrNull()?.album?.title ?: return@filterTo false
                isFolderAlbum(id, title) || group.mapNotNull { it.artist?.id }.distinct().size >= 3
            }
        if (notAlbums.isNotEmpty()) tracks.replaceAll { if (it.album?.id in notAlbums) it.withoutAlbum() else it }

        if (skipped > 0) {
            Timber.tag("LocalMusic").i("skipped $skipped files the player has no decoder for")
        }
        return tracks
    }

    /**
     * The artist a file name is claiming, or nothing.
     *
     * "Artist - Title.mp3" is the one convention almost every downloaded file
     * follows. Only the first dash is a separator, and only when both halves
     * look like words rather than a track number or a stray hyphen in a title.
     */
    private fun artistFromFileName(path: String?): String? {
        val name = path?.let { File(it).nameWithoutExtension } ?: return null
        val at = name.indexOf(" - ").takeIf { it > 0 } ?: return null
        val candidate = titleFromFileName(name.take(at))
        // "01 - Song" is a track number, not a person.
        if (candidate.isBlank() || candidate.all { it.isDigit() }) return null
        // Neither is the download site that put its name in front of the song.
        if (candidate.matches(Regex("(?i)(?:www\\.)?(?:$DOWNLOAD_SITES)[a-z0-9.\\-]*"))) return null
        if (candidate.length > 60) return null
        return candidate
    }


    /**
     * Whether the player has a decoder for this file.
     *
     * Media3 ships a fixed set: MP3, AAC and the MP4 family, FLAC, Vorbis,
     * Opus, WAV, Matroska, AMR, ALAC. It has none for Windows Media, Monkey's
     * Audio, DSD or Real Audio, and no amount of trying will play them.
     *
     * MediaStore's own mime type is trusted first. Some devices leave it
     * blank or wrong, so the file name is the fallback rather than a guess in
     * either direction: unknown is allowed through, since refusing to list a
     * file that would have played is the worse mistake.
     */
    private fun playable(mime: String, path: String?): Boolean {
        val refused = listOf(
            "x-ms-wma", "wma", "monkeys-audio", "ape", "dsd", "dsf", "dff",
            "vnd.rn-realaudio", "realaudio", "x-tta", "x-musepack", "musepack",
        )
        if (refused.any { mime.contains(it) }) return false
        val extension = path?.substringAfterLast('.', "")?.lowercase().orEmpty()
        return extension !in setOf("wma", "ape", "dsf", "dff", "dsd", "ra", "rm", "tta", "mpc")
    }

    /**
     * MediaStore's album-art table is often empty for files that were never
     * part of a real album, but the file itself may still carry a picture
     * frame. Reading it costs nothing and needs no network.
     */
    private fun embeddedArt(uri: Uri, songId: String): String? {
        val out = File(context.filesDir, "localart/${songId.substringAfter(SONG_PREFIX)}.jpg")
        if (out.exists() && out.length() > 0) return Uri.fromFile(out).toString()
        return runCatching {
            android.media.MediaMetadataRetriever().use { r ->
                r.setDataSource(context, uri)
                val bytes = r.embeddedPicture ?: return null
                out.parentFile?.mkdirs()
                out.writeBytes(bytes)
                Uri.fromFile(out).toString()
            }
        }.getOrNull()
    }

    /**
     * MediaStore hands out an album-art address for every album id whether or
     * not there is a picture behind it, so the only way to know is to open it.
     */
    private fun albumArtIfReadable(albumId: Long): String? {
        val uri = ContentUris.withAppendedId(ALBUM_ART, albumId)
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                if (stream.read() == -1) null else uri.toString()
            }
        }.getOrNull()
    }

    /** MediaStore counts in seconds; everything in the database is a LocalDateTime. */
    private fun Long.asDateTime(): LocalDateTime =
        LocalDateTime.ofInstant(Instant.ofEpochSecond(this), ZoneId.systemDefault())
}
