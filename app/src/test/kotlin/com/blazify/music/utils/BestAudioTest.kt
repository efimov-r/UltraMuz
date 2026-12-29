/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.utils

import com.blazify.innertube.models.response.PlayerResponse.StreamingData.Format
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BestAudioTest {
    private fun format(
        itag: Int,
        codec: String,
        label: String,
        bitrate: Int,
        channels: Int? = 2,
        dub: Boolean? = null,
        width: Int? = null,
    ) = Format(
        itag = itag,
        url = null,
        mimeType = "audio/webm; codecs=\"$codec\"",
        bitrate = bitrate,
        width = width,
        height = width,
        contentLength = null,
        quality = "tiny",
        fps = null,
        qualityLabel = null,
        averageBitrate = null,
        audioQuality = "AUDIO_QUALITY_$label",
        approxDurationMs = null,
        audioSampleRate = null,
        audioChannels = channels,
        loudnessDb = null,
        lastModified = null,
        signatureCipher = null,
        cipher = null,
        audioTrack = dub?.let { Format.AudioTrack(displayName = null, id = null, isAutoDubbed = it) },
    )

    private val opus = format(251, "opus", "MEDIUM", 140_000)
    private val opusLow = format(249, "opus", "LOW", 50_000)
    private val aac = format(140, "mp4a.40.2", "MEDIUM", 130_000)
    private val aacHigh = format(141, "mp4a.40.2", "HIGH", 260_000)

    @Test
    fun `the better label wins whatever the codec`() {
        assertEquals(aacHigh, bestAudioFormat(listOf(opus, aacHigh, aac)))
        assertEquals(aac, bestAudioFormat(listOf(opusLow, aac)))
    }

    @Test
    fun `Opus wins under the same label even with fewer bits`() {
        val smallOpus = opus.copy(bitrate = 110_000)
        assertEquals(smallOpus, bestAudioFormat(listOf(aac, smallOpus)))
    }

    @Test
    fun `more than two channels are left out`() {
        val surround = format(338, "opus", "HIGH", 480_000, channels = 4)
        assertEquals(opus, bestAudioFormat(listOf(surround, opus)))
        assertNull(bestAudioFormat(listOf(surround))) // the next client is asked instead
    }

    @Test
    fun `an automatic dub is only taken when there is no original`() {
        val dub = format(141, "mp4a.40.2", "HIGH", 260_000, dub = true)
        assertEquals(opus, bestAudioFormat(listOf(dub, opus)))
        assertEquals(dub, bestAudioFormat(listOf(dub)))
    }

    @Test
    fun `a song whose channels are not said still plays`() {
        val unsaid = opus.copy(audioChannels = null)
        assertEquals(unsaid, bestAudioFormat(listOf(unsaid)))
    }

    @Test
    fun `the picture is never taken for sound`() {
        assertNull(bestAudioFormat(listOf(format(248, "vp9", "HIGH", 2_000_000, width = 1920))))
        assertNull(bestAudioFormat(emptyList()))
    }
}
