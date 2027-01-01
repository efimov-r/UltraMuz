/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.ContentMetadataMutations
import com.blazify.innertube.models.response.PlayerResponse.StreamingData.Format
import com.blazify.music.di.PlayerCache
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The songs kept on the phone as they are played, and the only place that reads or writes the
 * player's cache. Downloads are not here: they have a cache of their own.
 *
 * What it says about a song comes from the cache itself and never from the library. The library
 * has one length for each song, the last one looked up, and the copy here and a downloaded one can
 * be two different files: by the other file's length a whole song looked cut short.
 */
@OptIn(UnstableApi::class)
@Singleton
class SongCache
@Inject
constructor(
    @PlayerCache private val cache: Cache,
) {
    /** The songs there is some audio of, whole or not. */
    val ids: Set<String>
        get() = cache.keys.filterNot { it.endsWith(PROGRESSIVE_SUFFIX) }.toSet()

    /** The space taken on the phone, in bytes. */
    val size: Long
        get() = cache.cacheSpace

    /** The length of the file [id] is kept from, when it is known. */
    fun lengthOf(id: String): Long? =
        heldFile(id)?.substringAfter('/')?.toLongOrNull()?.takeIf { it > 0 }
            ?: cache.savedLength(id)

    /** Whether all of [id] is here, so that it plays without a connection. */
    fun isWhole(id: String): Boolean {
        val length = lengthOf(id) ?: return false
        return cache.isCached(id, 0, length)
    }

    /** Whether [id] can at least begin from here. */
    fun hasStart(id: String): Boolean = cache.isCached(id, 0, 1)

    /**
     * Whether a read of [id] from [position] finds all it asks for here: [length] bytes, or
     * everything up to the end of the song when the length is left open.
     */
    fun holds(
        id: String,
        position: Long,
        length: Long,
    ): Boolean {
        val needed =
            when {
                length != C.LENGTH_UNSET.toLong() -> length
                else -> lengthOf(id)?.let { (it - position).coerceAtLeast(1) } ?: UNKNOWN_LENGTH_PROBE
            }
        return cache.isCached(id, position, needed)
    }

    /**
     * Notes that [id] was played to its end, which puts it in the Cached list. Only for a song that
     * is whole here, and the first time stays: the list goes by it.
     *
     * To be called only when a song finishes by itself, never when it is read: the songs ahead are
     * saved before anyone hears them, a short one in seconds, and the list is of what was listened to.
     *
     * The note is kept with the audio and goes when the audio goes. Kept in the library, it had to
     * be compared with the cache over and over, and a deleted download took it away from a song that
     * was still here.
     */
    fun markPlayed(
        id: String,
        at: Long = System.currentTimeMillis(),
    ) {
        if (!isWhole(id) || playedAt(id) != null) return
        cache.applyContentMetadataMutations(id, ContentMetadataMutations().set(PLAYED_KEY, at))
    }

    /** The songs played to their end that are still whole here, the latest first. */
    fun played(): List<String> =
        ids
            .mapNotNull { id -> playedAt(id)?.let { id to it } }
            .filter { (id, _) -> isWhole(id) }
            .sortedByDescending { (_, at) -> at }
            .map { (id, _) -> id }

    /**
     * [played], looked at again every few seconds, so a song played to its end joins the Cached list
     * and its card, and one removed from the cache leaves them, soon after. Only the cache's own
     * in-memory index is read on each look, never the library.
     */
    val playedSongs: Flow<List<String>> =
        flow {
            while (true) {
                emit(played())
                delay(PLAYED_CHECK_MS)
            }
        }.distinctUntilChanged()

    /**
     * Puts all that is held of [id] last in line to be let go of, as if it had just been played.
     *
     * The cache makes room piece by piece, starting with the pieces opened longest ago, and a piece
     * counts as opened only once the player gets to it. A long song not heard for a while could lose
     * its end, while it was playing, to the songs being saved after it.
     */
    fun keepLonger(id: String) =
        cache.getCachedSpans(id).forEach { piece ->
            val opened = cache.startReadWriteNonBlocking(id, piece.position, piece.length)
            // Let go of just now: what came back is a lock on the empty place, to be given up again.
            if (opened != null && !opened.isCached) cache.releaseHoleSpan(opened)
        }

    /**
     * Keeps what is held of [id] to one file, now that the song is to be read from [format]. False
     * when that cannot be done and the song has to be started over.
     *
     * YouTube answers through several clients, and they do not always offer the same file. A song
     * half cached from one and finished from another broke where the two met, and at every play after
     * that. So the cache remembers which file it holds, and a part of another one is dropped when the
     * song is read [fromStart].
     *
     * Further in, the player has already read the beginning of the other file and cannot go on with
     * this one. Audio cached before its file was remembered goes on there as it always did.
     */
    fun keepOneFile(
        id: String,
        format: Format,
        fromStart: Boolean,
    ): Boolean {
        val held = heldFile(id)
        if (held != null && isSameFile(held, format)) {
            // The length was left out the first time. Without it the song never counts as whole.
            if (held.endsWith("/null") && format.contentLength != null) rememberFile(id, format)
            return true
        }
        if (cache.getCachedSpans(id).isNotEmpty()) {
            if (!fromStart) return held == null
            cache.removeResource(id)
        }
        rememberFile(id, format)
        return true
    }

    /** Remembers the [length] of [id] as the server told it, for a song whose details came without one. */
    fun rememberLength(
        id: String,
        length: Long,
    ) {
        val mutations = ContentMetadataMutations()
        ContentMetadataMutations.setContentLength(mutations, length)
        cache.applyContentMetadataMutations(id, mutations)
    }

    /**
     * The key the last-resort progressive file of [id] is kept under. It is not the song's own, so
     * that the song does not count as cached and is looked up again next time.
     */
    fun progressiveKey(id: String): String = id + PROGRESSIVE_SUFFIX

    /** Lets go of [id], its last-resort copy too. */
    fun remove(id: String) {
        cache.removeResource(id)
        cache.removeResource(progressiveKey(id))
    }

    fun clear() = cache.keys.forEach { cache.removeResource(it) }

    /**
     * Reads songs from here, and what is missing from [upstream]. What came from there is kept,
     * unless [write] is off.
     */
    fun dataSource(
        upstream: DataSource.Factory,
        write: Boolean = true,
    ): CacheDataSource.Factory =
        CacheDataSource
            .Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstream)
            .apply { if (!write) setCacheWriteDataSinkFactory(null) }

    private fun playedAt(id: String): Long? = cache.getContentMetadata(id).get(PLAYED_KEY, 0L).takeIf { it > 0 }

    private fun heldFile(id: String): String? = cache.getContentMetadata(id).get(FILE_KEY, null as String?)

    private fun rememberFile(
        id: String,
        format: Format,
    ) = cache.applyContentMetadataMutations(
        id,
        ContentMetadataMutations().set(FILE_KEY, "${format.itag}/${format.contentLength}"),
    )

    /** YouTube leaves the length out now and then; the itag alone has to do in that case. */
    private fun isSameFile(
        held: String,
        format: Format,
    ): Boolean {
        val (itag, length) = held.split("/")
        return itag == "${format.itag}" &&
            (format.contentLength == null || length == "null" || length == "${format.contentLength}")
    }

    private companion object {
        /** Which of YouTube's files a song's cached audio comes from, as "itag/length". */
        const val FILE_KEY = ContentMetadata.KEY_CUSTOM_PREFIX + "file"

        /** When a song was first played to its end, in milliseconds. */
        const val PLAYED_KEY = ContentMetadata.KEY_CUSTOM_PREFIX + "played"

        const val PROGRESSIVE_SUFFIX = "#progressive"

        const val PLAYED_CHECK_MS = 2_000L

        /** How much of a song of unknown length has to be here for a read to go on from it. */
        const val UNKNOWN_LENGTH_PROBE = 512 * 1024L
    }
}

/** The length this cache has written down for [id] while saving it, when there is one. */
@OptIn(UnstableApi::class)
internal fun Cache.savedLength(id: String): Long? =
    ContentMetadata.getContentLength(getContentMetadata(id)).takeIf { it > 0 }
