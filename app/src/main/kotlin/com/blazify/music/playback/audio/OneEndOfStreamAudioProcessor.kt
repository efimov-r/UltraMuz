/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback.audio

import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor

/**
 * Tells [inner] only once that the sound has ended, until the next flush.
 *
 * Before a new speed or pitch, and at the end of a song, the player empties the sound it still holds and repeats the
 * end to [SonicAudioProcessor] on every pass. With the pitch lowered, each repeat makes Sonic add one more frame, so
 * there was always something left to empty: the music stopped, and no other song played until the app was restarted.
 * Stepping the pitch down to -12 froze 27 runs of 60 in a test on Media3 1.10.1 (androidx/media issue 3623, open).
 */
@UnstableApi
internal class OneEndOfStreamAudioProcessor(
    private val inner: AudioProcessor,
) : AudioProcessor by inner {
    private var endQueued = false

    // Kotlin's delegation leaves out the methods that have a body in the Java interface. Passed on by hand, or the
    // interface would answer that a new speed does not change how long the sound lasts.
    override fun getDurationAfterProcessorApplied(durationUs: Long): Long = inner.getDurationAfterProcessorApplied(durationUs)

    override fun queueEndOfStream() {
        if (endQueued) return
        endQueued = true
        inner.queueEndOfStream()
    }

    override fun flush(streamMetadata: AudioProcessor.StreamMetadata) {
        endQueued = false
        inner.flush(streamMetadata)
    }

    override fun reset() {
        endQueued = false
        inner.reset()
    }
}

/** What the sound of a song goes through: [processors], then Media3's own silence skipping, speed and pitch. */
@UnstableApi
internal fun songAudioProcessorChain(vararg processors: AudioProcessor): AudioProcessorChain {
    val chain =
        DefaultAudioSink.DefaultAudioProcessorChain(
            arrayOf(*processors),
            SilenceSkippingAudioProcessor(2_000_000, 20_000, 256),
            SonicAudioProcessor(),
        )
    val guarded =
        chain.audioProcessors
            .map { if (it is SonicAudioProcessor) OneEndOfStreamAudioProcessor(it) else it }
            .toTypedArray()
    return object : AudioProcessorChain by chain {
        override fun getAudioProcessors(): Array<AudioProcessor> = guarded
    }
}
