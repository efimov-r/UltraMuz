/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.recognition

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.blazify.shazamkit.models.RecognitionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAudioRecord
import java.util.concurrent.atomic.AtomicInteger

/**
 * Stopping a recognition while it listens. Cancel used to leave the microphone on, and leaving the
 * screen left an error behind that met whoever opened it next.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class MusicRecognitionCancelTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val reads = AtomicInteger()

    private val status get() = MusicRecognitionService.recognitionStatus.value

    @Before
    fun setUp() {
        shadowOf(context).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val microphone =
            object : ShadowAudioRecord.AudioRecordSource {
                override fun readInByteArray(
                    audioData: ByteArray,
                    offsetInBytes: Int,
                    sizeInBytes: Int,
                    isBlocking: Boolean,
                ): Int {
                    reads.incrementAndGet()
                    Thread.sleep(20) // a microphone gives sound no faster than it is heard
                    return sizeInBytes
                }
            }
        ShadowAudioRecord.setSourceProvider { microphone }
        MusicRecognitionService.reset()
    }

    @After
    fun tearDown() {
        MusicRecognitionService.reset()
        ShadowAudioRecord.clearSource()
    }

    private suspend fun CoroutineScope.listen(): Job {
        val before = reads.get()
        val recognition = launch(Dispatchers.Default) { MusicRecognitionService.recognize(context) }
        withTimeout(10_000) { while (reads.get() < before + 3) delay(10) }
        assertEquals(RecognitionStatus.Listening, status)
        return recognition
    }

    private suspend fun assertMicrophoneClosed() {
        val closedAt = reads.get()
        delay(200)
        assertEquals(closedAt, reads.get())
    }

    @Test
    fun `cancel closes the microphone and nothing comes up later`() = runBlocking {
        val recognition = listen()
        MusicRecognitionService.reset()
        withTimeout(2_000) { recognition.join() }
        assertMicrophoneClosed()
        assertEquals(RecognitionStatus.Ready, status)
    }

    @Test
    fun `leaving the screen while it listens is not an error`() = runBlocking {
        val recognition = listen()
        MusicRecognitionService.clearResult()
        withTimeout(2_000) { recognition.cancelAndJoin() }
        assertMicrophoneClosed()
        assertEquals(RecognitionStatus.Ready, status)
    }

    @Test
    fun `leaving the screen does not stop what the tile started`() = runBlocking {
        val recognition = listen()
        MusicRecognitionService.clearResult()
        delay(100)
        assertEquals(true, recognition.isActive)
        assertEquals(RecognitionStatus.Listening, status)
        MusicRecognitionService.reset()
    }

    @Test
    fun `a new recognition stops the old one and keeps its own status`() = runBlocking {
        val old = listen()
        val new = listen()
        withTimeout(2_000) { old.join() }
        assertEquals(true, new.isActive)
        assertEquals(RecognitionStatus.Listening, status)
        MusicRecognitionService.reset()
    }
}
