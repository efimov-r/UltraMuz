/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback.audio

import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessingPipeline
import androidx.media3.common.audio.AudioProcessor
import com.blazify.music.eq.audio.CustomEqualizerAudioProcessor
import com.google.common.collect.ImmutableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class SongAudioProcessorChainTest {
    /** A song on its way through the player's sound steps, as DefaultAudioSink takes it. */
    private class Song(
        private val sampleRate: Int = 44_100,
    ) {
        private val chain =
            songAudioProcessorChain(
                VolumeNormalizationAudioProcessor(),
                CustomEqualizerAudioProcessor(),
                SilenceDetectorAudioProcessor {},
            )
        private val pipeline = AudioProcessingPipeline(ImmutableList.copyOf(chain.audioProcessors))
        private var phase = 0.0

        fun duration(us: Long): Long = chain.getMediaDuration(us)

        fun set(
            speed: Float,
            semitones: Int,
        ) {
            chain.applyPlaybackParameters(PlaybackParameters(speed, 2f.pow(semitones / 12f)))
            pipeline.configure(AudioProcessor.AudioFormat(sampleRate, 2, C.ENCODING_PCM_16BIT))
            pipeline.flush(AudioProcessor.StreamMetadata.DEFAULT)
        }

        /** Plays [frames] of a tone and answers how many came out. */
        fun play(frames: Int): Int {
            val input = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.nativeOrder())
            repeat(frames) {
                phase += 2 * PI * 220 / sampleRate
                val sample = (sin(phase) * 9000).toInt().toShort()
                input.putShort(sample).putShort(sample)
            }
            input.flip()
            var played = 0
            while (input.hasRemaining()) {
                pipeline.queueInput(input)
                do {
                    val taken = take()
                    played += taken
                } while (taken > 0)
            }
            return played
        }

        /** Takes out all that is left, as before a new speed or pitch; null when it never ends. */
        fun empty(): Int? {
            pipeline.queueEndOfStream()
            var played = 0
            repeat(MOST_PASSES) {
                if (pipeline.isEnded) return played
                played += take()
            }
            return null
        }

        private fun take(): Int {
            val output = pipeline.output
            val frames = output.remaining() / 4
            output.position(output.limit())
            return frames
        }
    }

    private fun assertEnds(
        song: Song,
        what: String,
    ) = assertTrue("$what never ended", song.empty() != null)

    @Test
    fun `stepping the pitch down to the lowest does not freeze the player`() {
        repeat(RUNS) { seed ->
            val random = Random(seed)
            val song = Song(if (seed % 2 == 0) 44_100 else 48_000)
            for (semitones in 0 downTo -12) {
                song.set(1f, semitones)
                repeat(random.nextInt(1, 12)) { song.play(1024) }
                assertEnds(song, "run $seed at $semitones semitones")
            }
        }
    }

    @Test
    fun `changing speed and pitch together does not freeze the player`() {
        repeat(RUNS) { seed ->
            val random = Random(seed)
            val song = Song()
            repeat(12) {
                val speed = random.nextInt(5, 41) * 0.05f
                val semitones = random.nextInt(-12, 13)
                song.set(speed, semitones)
                repeat(random.nextInt(1, 12)) { song.play(1024) }
                assertEnds(song, "run $seed at speed $speed and $semitones semitones")
            }
        }
    }

    @Test
    fun `a song with a lowered pitch comes to its end`() {
        repeat(RUNS) { seed ->
            val song = Song()
            song.set(1f, -11) // of the twelve steps, the one that froze here
            repeat(20) { song.play(1024) }
            song.play(Random(seed).nextInt(1, 1024))
            assertEnds(song, "run $seed")
        }
    }

    @Test
    fun `the sound goes on after a change, at the new speed`() {
        val song = Song()
        song.set(1f, -5)
        song.play(44_100)
        song.empty()
        song.set(2f, 0)
        val played = song.play(441_000) + song.empty()!!
        assertEquals(220_500.0, played.toDouble(), 2_000.0) // ten seconds in five
        assertEquals(10_000_000.0, song.duration(5_000_000).toDouble(), 50_000.0)
    }

    private companion object {
        const val RUNS = 60

        /** Emptying takes one or two passes. */
        const val MOST_PASSES = 400
    }
}
