/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import android.content.Context
import androidx.media3.common.util.Util
import androidx.media3.database.DatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import com.blazify.innertube.YouTube
import com.blazify.music.db.MusicDatabase
import com.blazify.music.db.entities.FormatEntity
import com.blazify.music.db.entities.SongEntity
import com.blazify.music.di.DownloadCache
import com.blazify.music.lyrics.LyricsHelper
import com.blazify.music.models.toMediaMetadata
import com.blazify.music.utils.OfflineCovers
import com.blazify.music.utils.YTPlayerUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.distinctUntilChanged
import com.blazify.music.utils.dataStore
import com.blazify.music.constants.DownloadOnWifiOnlyKey
import androidx.media3.exoplayer.scheduler.Requirements
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import timber.log.Timber
import java.io.IOException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.Executor
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadUtil
@Inject
constructor(
    @ApplicationContext private val context: Context,
    val database: MusicDatabase,
    val databaseProvider: DatabaseProvider,
    @DownloadCache val downloadCache: Cache,
    val songCache: SongCache,
    private val lyricsHelper: LyricsHelper,
    private val songFiles: SongFiles,
    private val failures: DownloadFailures,
) {
    private val TAG = "DownloadUtil"
    // Read and written by up to three downloads at once, so a map made for that.
    private val songUrlCache = java.util.concurrent.ConcurrentHashMap<String, Pair<String, Long>>()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val downloads = MutableStateFlow<Map<String, Download>>(emptyMap())

    /** Downloads that turned out to be damaged since the app started: see [markDamaged]. */
    private val damaged: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    private val dataSourceFactory =
        ResolvingDataSource.Factory(
            songCache.dataSource(
                OkHttpDataSource.Factory(
                    OkHttpClient.Builder()
                        .proxy(YouTube.proxy)
                        .dns(com.blazify.innertube.NetworkRoute.dns)
                        .proxyAuthenticator { _, response ->
                            YouTube.proxyAuth?.let { auth ->
                                response.request.newBuilder()
                                    .header("Proxy-Authorization", auth)
                                    .build()
                            } ?: response.request
                        }
                        .build(),
                ),
                // A song the player already holds whole is read from here, but a download is not written
                // into the player's cache as well: it is kept in the download cache. Writing both
                // put every downloaded byte on the phone twice, and one long mix pushed out of the
                // player's cache the songs that had been listened to.
                write = false,
            ),
        ) { dataSpec ->
            val mediaId = dataSpec.key ?: error("No media id")

            // A download that began online goes on from the same address, whatever the player has
            // cached meanwhile.
            songUrlCache[mediaId]?.takeIf { it.second > System.currentTimeMillis() }?.let {
                return@Factory fromNetwork(dataSpec, it.first)
            }

            // The size of the file this download began with, when it is picked up part way.
            val begunLength = downloadCache.savedLength(mediaId).takeIf { dataSpec.position > 0 }

            // Only a song already whole in the cache is copied from there. Of one played part of the
            // way through nothing is taken: YouTube may offer another file now, and the download came
            // out as halves of two files that broke where they met.
            val cachedLength = songCache.lengthOf(mediaId)
            if (cachedLength != null &&
                cachedLength > dataSpec.position &&
                (begunLength == null || begunLength == cachedLength) &&
                songCache.isWhole(mediaId)
            ) {
                // Up to the end and no further: past it there is only the song's ID to ask for.
                return@Factory if (dataSpec.length < 0) dataSpec.subrange(0, cachedLength - dataSpec.position) else dataSpec
            }

            val playbackData = runBlocking(Dispatchers.IO) {
                YTPlayerUtils.playerResponseForPlayback(mediaId)
            }.getOrElse { error ->
                // Only a song YouTube will not play at all is given up on. Anything else — a busy
                // moment with a whole playlist asked for at once, a check that clears, a dropped
                // connection — goes back as a network error, which the download waits out and
                // tries again instead of failing for good at the first refusal.
                if (YTPlayerUtils.isSongUnavailable(error)) throw error
                throw IOException("Could not look up $mediaId", error)
            }
            // Only the last-resort 360p file answered: a download is kept, so it waits and tries
            // again for the real sound instead of saving the low-quality copy.
            if (playbackData.isProgressive) throw IOException("Only a low-quality copy of $mediaId is available now")
            val format = playbackData.format

            // Some songs, uploads above all, arrive without a length. Asking the file itself is
            // worth a try, but not knowing is no reason to give up on the download.
            val actualContentLength = format.contentLength ?: runCatching {
                val client = OkHttpClient.Builder()
                    .proxy(YouTube.proxy)
                    .dns(com.blazify.innertube.NetworkRoute.dns)
                    .proxyAuthenticator { _, response ->
                        YouTube.proxyAuth?.let { auth ->
                            response.request.newBuilder()
                                .header("Proxy-Authorization", auth)
                                .build()
                        } ?: response.request
                    }
                    .build()
                val request = okhttp3.Request.Builder()
                    .head()
                    .url(playbackData.streamUrl)
                    .build()
                client.newCall(request).execute().use { response ->
                    response.header("Content-Length")?.toLongOrNull()
                }
            }.getOrNull()

            // The rest of another file does not fit what is saved already. The download waits and asks
            // again, and if the same file never comes back it starts over at the next start of the app.
            if (begunLength != null && actualContentLength != null && begunLength != actualContentLength) {
                throw IOException("Only another file of $mediaId is offered now")
            }

            database.query {
                if (actualContentLength != null) {
                    upsert(
                        FormatEntity(
                            id = mediaId,
                            itag = format.itag,
                            mimeType = format.mimeType.split(";")[0],
                            codecs = format.mimeType.split("codecs=")[1].removeSurrounding("\""),
                            bitrate = format.bitrate,
                            sampleRate = format.audioSampleRate,
                            contentLength = actualContentLength,
                            loudnessDb = playbackData.audioConfig?.loudnessDb,
                            perceptualLoudnessDb = playbackData.audioConfig?.perceptualLoudnessDb,
                        ),
                    )
                }

                // Metadata registration only — the song is intentionally NOT marked as downloaded
                // here. That belongs solely to onDownloadChanged()'s STATE_COMPLETED branch below,
                // which only fires once the download has actually finished. Marking it here
                // (at URL-resolve time, i.e. the moment the download merely *starts*) would
                // date the download before a single byte is written.
                // A song already saved is left as it is: writing the same row back told every
                // song list on screen to read itself again, at each download that started.
                if (getSongByIdBlocking(mediaId) == null) {
                    upsert(
                        SongEntity(
                            id = mediaId,
                            title = playbackData.videoDetails?.title ?: "Unknown",
                            duration = playbackData.videoDetails?.lengthSeconds?.toIntOrNull() ?: 0,
                            thumbnailUrl = playbackData.videoDetails?.thumbnail?.thumbnails?.lastOrNull()?.url,
                        )
                    )
                }
            }

            val streamUrl = playbackData.streamUrl.let {
                if (actualContentLength != null) "${it}&range=0-${actualContentLength}" else it
            }

            // Addresses that have run out are of no use; with hundreds of songs going through,
            // keeping every one of them only grew.
            val now = System.currentTimeMillis()
            songUrlCache.values.removeIf { it.second <= now }
            songUrlCache[mediaId] = streamUrl to (now + playbackData.streamExpiresInSeconds * 1000L)
            fromNetwork(dataSpec, streamUrl)
        }

    /**
     * Reads from [streamUrl] alone. The player's cache keeps songs under their IDs, so a read
     * without one passes by whatever part of the song it holds.
     */
    private fun fromNetwork(
        dataSpec: DataSpec,
        streamUrl: String,
    ): DataSpec = dataSpec.buildUpon().setUri(streamUrl).setKey(null).build()

    val downloadNotificationHelper =
        DownloadNotificationHelper(context, ExoDownloadService.CHANNEL_ID)

    @OptIn(DelicateCoroutinesApi::class)
    val downloadManager: DownloadManager =
        DownloadManager(
            context,
            databaseProvider,
            downloadCache,
            dataSourceFactory,
            Executor(Runnable::run)
        ).apply {
            maxParallelDownloads = 3
            // A whole playlist at once can meet a few refusals in a row before YouTube settles;
            // each retry waits a little longer than the one before.
            minRetryCount = 10
            addListener(
                object : DownloadManager.Listener {
                    override fun onDownloadChanged(
                        downloadManager: DownloadManager,
                        download: Download,
                        finalException: Exception?,
                    ) {
                        // Deleted or downloaded anew: what was wrong with the old file is gone with it.
                        damaged -= download.request.id
                        // A download that fails says so, rather than quietly not being there later.
                        if (download.state == Download.STATE_FAILED) {
                            failures.notDownloaded(
                                download.request.id,
                                Util.fromUtf8Bytes(download.request.data),
                                finalException,
                            )
                        } else {
                            failures.forget(download.request.id)
                        }
                        downloads.update { map ->
                            map.toMutableMap().apply {
                                set(download.request.id, download)
                            }
                        }

                        scope.launch {
                            when (download.state) {
                                Download.STATE_COMPLETED -> {
                                    retries.edit().remove(download.request.id).apply()
                                    database.markDownloaded(download.request.id, LocalDateTime.now())
                                    // Its cover too, or it plays offline as a blank square.
                                    OfflineCovers.save(context, database.song(download.request.id).first()?.song?.thumbnailUrl)
                                    // Files are made one after another, and the lyrics need not wait for their turn.
                                    scope.launch { songFiles.write(download.request.id) }
                                    // A downloaded song should work fully offline —
                                    // fetch and store its lyrics now, while we still
                                    // have network.
                                    ensureLyricsAvailableOffline(download.request.id)
                                }
                                Download.STATE_FAILED,
                                Download.STATE_STOPPED,
                                Download.STATE_REMOVING -> {
                                    database.unmarkDownloaded(download.request.id)
                                }
                                else -> {
                                }
                            }
                        }
                    }

                    override fun onDownloadRemoved(
                        downloadManager: DownloadManager,
                        download: Download,
                    ) {
                        // The library was told when the deleting began: see STATE_REMOVING above. Told again
                        // here it refused every time, since this runs on the main thread, and the deleted
                        // download stayed in the list until the app was started again.
                        downloads.update { it - download.request.id }
                    }
                }
            )
        }

    /** How many times each unfinished download has been asked for again at a start. */
    private val retries by lazy {
        context.getSharedPreferences("download_retries", Context.MODE_PRIVATE)
    }

    init {
        // With Download only on Wi-Fi on, downloads wait for an unmetered network and
        // pick up again by themselves when the phone connects to one.
        scope.launch {
            context.dataStore.data.map { it[DownloadOnWifiOnlyKey] ?: false }
                .distinctUntilChanged()
                .collect { wifiOnly ->
                    val requirements =
                        Requirements(if (wifiOnly) Requirements.NETWORK_UNMETERED else Requirements.NETWORK)
                    withContext(Dispatchers.Main) { downloadManager.requirements = requirements }
                }
        }

        val result = mutableMapOf<String, Download>()
        val cursor = downloadManager.downloadIndex.getDownloads()
        val unfinished = mutableListOf<Download>()
        while (cursor.moveToNext()) {
            result[cursor.download.request.id] = cursor.download
            if (cursor.download.state == Download.STATE_FAILED) unfinished += cursor.download
        }
        downloads.value = result

        // Downloads the phone gave up on — the app was closed, the service was stopped, the
        // connection went — are asked for again. Someone who sent a playlist to download should
        // find it downloaded, not half of it with nothing said.
        //
        // But only for songs still wanted, and only a few times. A song deleted from the library
        // and its playlists kept its failed download, which was asked for again at every start
        // and said "Download failed" each time for a song the person had already removed; and a
        // song YouTube never lets download failed for ever. Those are let go instead.
        if (unfinished.isNotEmpty()) {
            scope.launch(Dispatchers.IO) {
                val again = mutableListOf<Download>()
                val letGo = mutableListOf<String>()
                unfinished.forEach { download ->
                    val id = download.request.id
                    val song = runCatching { database.song(id).first() }.getOrNull()
                    val wanted =
                        song != null &&
                            (song.song.inLibrary != null || song.song.liked ||
                                runCatching { database.playlistSongMaps(id).isNotEmpty() }.getOrDefault(false))
                    val tries = retries.getInt(id, 0)
                    if (wanted && tries < MAX_RETRIES) {
                        retries.edit().putInt(id, tries + 1).apply()
                        // From the beginning: the file its saved part belongs to may be gone.
                        downloadCache.removeResource(id)
                        again += download
                    } else {
                        retries.edit().remove(id).apply()
                        letGo += id
                    }
                }
                Timber.tag(TAG).i("Downloads that did not finish: asking again for ${again.size}, letting go of ${letGo.size}")
                withContext(Dispatchers.Main) {
                    letGo.forEach { downloadManager.removeDownload(it) }
                    again.forEach { downloadManager.addDownload(it.request) }
                    downloadManager.resumeDownloads()
                }
            }
        } else {
            downloadManager.resumeDownloads()
        }

        scope.launch {
            runCatching { database.settleDownloads { downloads.value } }
                .onFailure { Timber.tag(TAG).w(it, "The library and the downloads may not agree until the next start") }
            // Once the app has come up: after a long playlist there can be many files to make.
            delay(FILES_DELAY_MS)
            songFiles.finishWriting(downloadedIds)
        }
    }

    fun getDownload(songId: String): Flow<Download?> = downloads.map { it[songId] }

    /**
     * Whether [id] is downloaded. The player, the queue and the lists of saved songs all ask here,
     * so where a download is kept matters to nobody else.
     *
     * It goes by the download itself and not by the library, which also keeps on record the songs
     * downloaded before it came here from a backup, with no audio on this phone.
     */
    fun isDownloaded(id: String): Boolean = id !in damaged && isFinishedDownload(downloads.value[id]?.state)

    /** Every downloaded song, by the same rule as [isDownloaded]. */
    val downloadedIds: Set<String>
        get() = downloads.value.filter { (id, download) -> id !in damaged && isFinishedDownload(download.state) }.keys

    /**
     * Whether [id] can be played from its download. Asked once, as the song starts: unlike
     * [isDownloaded] it looks for the audio itself, and a download with a part missing counts as
     * damaged from then on.
     */
    fun hasWholeDownload(id: String): Boolean {
        if (!isDownloaded(id)) return false
        if (downloadCache.holdsDownload(id)) return true
        markDamaged(id)
        return false
    }

    /**
     * Stops counting the download of [id] as one until the app is started again, or the song is
     * deleted or downloaded anew. It plays from the song cache or online meanwhile, as if it had
     * never been downloaded. A download already being deleted is left as it is.
     */
    fun markDamaged(id: String) {
        if (!isDownloaded(id)) return
        Timber.tag(TAG).w("The download of $id is damaged, playing it from elsewhere")
        damaged += id
    }

    /** Reads downloaded songs and nothing else: a part that is missing is an error, not a reason to go online. */
    fun dataSource(): DataSource.Factory =
        CacheDataSource
            .Factory()
            .setCache(downloadCache)
            .setCacheWriteDataSinkFactory(null)

    /**
     * Fetch + cache lyrics for a song that was just downloaded, so they are
     * available offline. Skips when lyrics are already cached or the duration is
     * unknown (fuzzy providers would cache wrong lyrics permanently). NOT_FOUND
     * is never cached — a later online play can still retry.
     */
    private suspend fun ensureLyricsAvailableOffline(songId: String) {
        try {
            val song = database.song(songId).first() ?: return
            val mediaMetadata = song.toMediaMetadata()
            if (mediaMetadata.duration <= 0) return
            lyricsHelper.saveLyrics(mediaMetadata)
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Failed to cache offline lyrics for $songId")
        }
    }

    fun release() {
        scope.cancel()
    }

    companion object {
        /** Starts at which an unfinished download is asked for again before it is let go. */
        private const val MAX_RETRIES = 3

        private const val FILES_DELAY_MS = 5_000L
    }
}

/**
 * Whether a download in [state] has all of the song. One still running, stopped, failed or being
 * deleted does not, and neither does a song nobody asked to download, which has no state at all.
 */
internal fun isFinishedDownload(state: Int?): Boolean = state == Download.STATE_COMPLETED

/**
 * Makes the library agree with the [downloads] on this phone, which are kept apart from it. The two
 * part when Android brings the library back without any audio, as on a new phone, and when the app is
 * stopped between the end of a download and the mark for it: such a song was in no list at all.
 *
 * A song with no download here loses the number of its file, which is of another phone. With it kept,
 * the song counted as having its file, and got none when it was downloaded again.
 */
internal suspend fun MusicDatabase.settleDownloads(downloads: () -> Map<String, Download>) =
    withTransaction {
        val marked = downloadedFiles().associateBy { it.songId }
        // Asked for after the library was read: a song is marked only once its download has finished.
        val here = downloads()
        marked.values.forEach { file ->
            when (here[file.songId]?.state) {
                null -> if (file.mediaId != null) forgetFile(file.songId)
                // As when it happens with the app running. One being downloaded anew keeps its file.
                Download.STATE_FAILED, Download.STATE_STOPPED, Download.STATE_REMOVING -> unmarkDownloaded(file.songId)
            }
        }
        here.values.filter { isFinishedDownload(it.state) && it.request.id !in marked }.forEach { download ->
            val finishedAt = Instant.ofEpochMilli(download.updateTimeMs).atZone(ZoneId.systemDefault()).toLocalDateTime()
            markDownloaded(download.request.id, finishedAt)
        }
    }

/**
 * Whether the audio of a finished download of [id] is all here. Where its length was never written
 * down, a beginning is enough: the download said it was finished, and nothing says otherwise.
 */
internal fun Cache.holdsDownload(id: String): Boolean = isCached(id, 0, savedLength(id) ?: 1)
