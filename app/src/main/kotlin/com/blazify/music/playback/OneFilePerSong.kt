/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.ContentMetadataMutations
import com.blazify.innertube.models.response.PlayerResponse.StreamingData.Format

/** Which of YouTube's files a song's cached audio comes from, as "itag/length". */
@OptIn(UnstableApi::class)
private const val FILE_KEY = ContentMetadata.KEY_CUSTOM_PREFIX + "file"

/**
 * Keeps what the cache holds of [mediaId] to one file, now that the song is to be read from
 * [format]. False when that cannot be done and the song has to be started over.
 *
 * YouTube answers through several clients, and they do not always offer the same file. A song
 * half cached from one and finished from another broke where the two met, and at every play after
 * that. So the cache remembers which file it holds, and a part of another one is dropped when the
 * song is read [fromStart].
 *
 * Further in, the player has already read the beginning of the other file and cannot go on with
 * this one. Audio cached before its file was remembered goes on there as it always did.
 */
@OptIn(UnstableApi::class)
internal fun Cache.keepOneFile(
    mediaId: String,
    format: Format,
    fromStart: Boolean,
): Boolean {
    val held = getContentMetadata(mediaId).get(FILE_KEY, null as String?)
    if (held != null && isSameFile(held, format)) return true
    if (getCachedSpans(mediaId).isNotEmpty()) {
        if (!fromStart) return held == null
        removeResource(mediaId)
    }
    applyContentMetadataMutations(
        mediaId,
        ContentMetadataMutations().set(FILE_KEY, "${format.itag}/${format.contentLength}"),
    )
    return true
}

/** YouTube leaves the length out now and then; the itag alone has to do in that case. */
private fun isSameFile(
    held: String,
    format: Format,
): Boolean {
    val (itag, length) = held.split("/")
    return itag == "${format.itag}" &&
        (format.contentLength == null || length == "null" || length == "${format.contentLength}")
}
