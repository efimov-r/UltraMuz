/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.utils

import com.blazify.innertube.models.response.PlayerResponse.StreamingData.Format

/**
 * The best sound among [formats], for listening and for downloads alike.
 *
 * There is one rule and nothing to set. While listening and downloading each chose in their own
 * way, one song could be kept as halves of two different files.
 *
 * More than two channels are left out: the equalizer refuses them and the song does not start.
 * An automatic dub is taken only when there is no original. Then YouTube's own label decides,
 * Opus goes before AAC under the same label, and the bitrate settles the rest.
 */
internal fun bestAudioFormat(formats: List<Format>): Format? {
    val playable = formats.filter { it.isAudio && (it.audioChannels ?: 2) <= 2 }
    return playable
        .filter { it.isOriginal }
        .ifEmpty { playable }
        .maxWithOrNull(compareBy<Format>({ labelRank(it) }, { codecRank(it) }, { it.bitrate }))
}

private fun labelRank(format: Format): Int =
    when (format.audioQuality) {
        "AUDIO_QUALITY_HIGH" -> 3
        "AUDIO_QUALITY_MEDIUM" -> 2
        "AUDIO_QUALITY_LOW" -> 1
        else -> 0
    }

private fun codecRank(format: Format): Int =
    when {
        format.mimeType.contains("opus", ignoreCase = true) -> 2
        format.mimeType.contains("mp4a", ignoreCase = true) -> 1
        else -> 0
    }
