/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import com.blazify.music.R
import com.blazify.music.db.MusicDatabase
import com.blazify.music.di.DownloadCache
import com.blazify.music.utils.LocalFileTags
import com.blazify.music.utils.OfflineCovers
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Puts downloaded songs into the phone's Music folder as ordinary files, which other players see too.
 *
 * The file is made ready inside the app and only then copied to Music. Until it is there whole,
 * Android keeps it from every other app, and the library does not count it as the song's file.
 * Whatever stops halfway is settled at the next start: see [finishWriting].
 */
@OptIn(UnstableApi::class)
@Singleton
class SongFiles
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    @DownloadCache private val downloads: Cache,
    private val failures: DownloadFailures,
) {
    private val resolver = context.contentResolver
    private val music = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    private val albums = AlbumLookup(database)

    /** One song at a time: an album finishes almost at once, and each song takes room for two copies. */
    private val writing = Mutex()

    private val work get() = File(context.cacheDir, "song_files")

    /** Copies of the app made for testing have a folder of their own, to stay out of the real music. */
    private val root: String
        get() {
            val name = context.getString(R.string.app_name)
            return if (name == APP_NAME) Environment.DIRECTORY_MUSIC else "${Environment.DIRECTORY_MUSIC}/$name"
        }

    /**
     * Makes the file of [id], whose download has finished. A song that has one is left as it is. When
     * it does not work out the song still plays from its download, and the next start tries again:
     * [atStart] is for that second try, which says less when it fails too.
     */
    suspend fun write(
        id: String,
        atStart: Boolean = false,
    ) {
        writing.withLock {
            withContext(Dispatchers.IO) {
                try {
                    make(id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.tag(TAG).w(e, "No file in Music for $id yet")
                    // A song deleted meanwhile is not missing one.
                    if (database.lacksFile(id)) failures.withoutFile(id, e, atStart)
                } finally {
                    work.deleteRecursively()
                }
            }
        }
    }

    /**
     * Picks up what the app was stopped in the middle of: settles the files left half done, and makes
     * those still missing for the [finished] downloads.
     */
    suspend fun finishWriting(finished: Set<String>) {
        val missing =
            writing.withLock {
                withContext(Dispatchers.IO) {
                    work.deleteRecursively()
                    runCatching { settleUnfinished() }.onFailure { Timber.tag(TAG).w(it, "Unfinished files stay for now") }
                    database.songsWithoutFile().filter { it in finished }
                }
            }
        missing.forEach { write(it, atStart = true) }
    }

    private suspend fun make(id: String) {
        // While it waited for its turn the song may have been deleted.
        if (!database.lacksFile(id)) return
        val saved = database.song(id).first() ?: return
        checkRoom(id)
        val file = SongRepack.repack(downloads, id, work)
        val song = albums.withAlbum(saved)
        val tags = SongTags.of(song, albums.find(song))
        val picture = song.song.thumbnailUrl
        // Mostly saved already, but a song that waited for the next start may have missed it.
        OfflineCovers.save(context, picture)
        LocalFileTags.fill(file, tags.fields(file.extension), picture?.let { OfflineCovers.fileFor(context, it) })
        publish(id, file, tags.folder(root), tags.fileName(file.extension))
    }

    /** The file is on the phone twice for a moment, here and in Music. */
    private fun checkRoom(id: String) {
        val needed = 2 * downloads.getCachedBytes(id, 0, Long.MAX_VALUE) + ROOM_TO_SPARE_BYTES
        val free = context.cacheDir.usableSpace
        if (free < needed) throw NoRoomException("$free bytes free, and $needed are needed")
    }

    /**
     * Copies [file] to [folder] in Music under [name] and writes its number down as the file of [id].
     *
     * The number goes down before the file is shown to others. Stopped in between, the file is known
     * to be whole at the next start. The other way round it would be a stranger's file by then, and
     * the song would get a second one.
     */
    internal fun publish(
        id: String,
        file: File,
        folder: String,
        name: String,
    ) {
        val values =
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                // Left to itself, Android takes an .m4a for an MP3 until it has read it.
                if (file.extension == "m4a") put(MediaStore.MediaColumns.MIME_TYPE, "audio/mp4")
                put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        val uri = resolver.insert(music, values) ?: throw IOException("Android did not take $name into $folder")
        var kept = false
        try {
            val target = resolver.openOutputStream(uri) ?: throw IOException("$uri did not open for writing")
            target.use { to -> file.inputStream().use { it.copyTo(to) } }
            kept = database.setFile(id, ContentUris.parseId(uri)) > 0
        } finally {
            // Also when the song was deleted while its file was being written.
            if (!kept) resolver.delete(uri, null, null)
        }
        if (kept) show(uri)
    }

    private fun show(uri: Uri) {
        val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        if (resolver.update(uri, values, null, null) == 0) throw IOException("$uri is gone")
    }

    /** A file whose number was written down is whole, and any other may be cut short anywhere. */
    private fun settleUnfinished() {
        unfinished().forEach { mediaId ->
            val uri = ContentUris.withAppendedId(music, mediaId)
            if (database.isSongFile(mediaId)) show(uri) else resolver.delete(uri, null, null)
        }
    }

    /** The app's own files that Android still keeps from everybody else. */
    private fun unfinished(): List<Long> {
        val columns = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.MediaColumns.IS_PENDING} = 1 AND ${MediaStore.MediaColumns.OWNER_PACKAGE_NAME} = ?"
        val own = arrayOf(context.packageName)
        // Unless asked for, they are left out of every answer.
        val found =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val query =
                    Bundle().apply {
                        putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_ONLY)
                        putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                        putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, own)
                    }
                resolver.query(music, columns, query, null)
            } else {
                @Suppress("DEPRECATION")
                resolver.query(MediaStore.setIncludePending(music), columns, selection, own, null)
            }
        return found?.use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getLong(0)) } }.orEmpty()
    }

    private companion object {
        const val TAG = "SongFiles"

        /** What the app is called when it is not a copy made for testing. */
        const val APP_NAME = "UltraMuz"

        /** Left free besides the two copies: the cover goes into both, and a full phone is no good to anybody. */
        const val ROOM_TO_SPARE_BYTES = 32 * 1024 * 1024L
    }
}
