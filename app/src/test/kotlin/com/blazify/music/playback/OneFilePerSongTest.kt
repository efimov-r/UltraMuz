/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import android.content.Context
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.test.core.app.ApplicationProvider
import com.blazify.innertube.models.response.PlayerResponse.StreamingData.Format
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class OneFilePerSongTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var cache: SimpleCache

    @Before
    fun setUp() {
        cache = SimpleCache(File(context.cacheDir, "songs"), NoOpCacheEvictor(), StandaloneDatabaseProvider(context))
    }

    @After
    fun tearDown() = cache.release()

    private fun format(
        itag: Int,
        length: Long?,
    ) = Format(
        itag = itag,
        url = null,
        mimeType = "audio/webm; codecs=\"opus\"",
        bitrate = 140_000,
        width = null,
        height = null,
        contentLength = length,
        quality = "tiny",
        fps = null,
        qualityLabel = null,
        averageBitrate = null,
        audioQuality = null,
        approxDurationMs = null,
        audioSampleRate = null,
        audioChannels = 2,
        loudnessDb = null,
        lastModified = null,
        signatureCipher = null,
        cipher = null,
        audioTrack = null,
    )

    /** Puts the first ten bytes of the song in the cache, as playing it for a moment does. */
    private fun cacheBeginning() {
        val hole = cache.startReadWrite("song", 0, 10)
        val file = cache.startFile("song", 0, 10)
        file.writeBytes(ByteArray(10))
        cache.commitFile(file, 10)
        cache.releaseHoleSpan(hole)
    }

    private fun beginningIsCached() = cache.isCached("song", 0, 10)

    @Test
    fun `the same file goes on from what is cached`() {
        cache.keepOneFile("song", format(251, 3_000), fromStart = true)
        cacheBeginning()
        assertTrue(cache.keepOneFile("song", format(251, 3_000), fromStart = true))
        assertTrue(cache.keepOneFile("song", format(251, null), fromStart = false)) // the length is left out now and then
        assertTrue(beginningIsCached())
    }

    @Test
    fun `part of another file is dropped when the song starts`() {
        cache.keepOneFile("song", format(140, 2_000), fromStart = true)
        cacheBeginning()
        assertTrue(cache.keepOneFile("song", format(251, 3_000), fromStart = true))
        assertFalse(beginningIsCached())
        cacheBeginning()
        assertTrue(cache.keepOneFile("song", format(251, 3_000), fromStart = false)) // the new file is remembered
    }

    @Test
    fun `another file cannot take over part way through`() {
        cache.keepOneFile("song", format(140, 2_000), fromStart = true)
        cacheBeginning()
        assertFalse(cache.keepOneFile("song", format(251, 3_000), fromStart = false))
    }

    @Test
    fun `audio cached before files were remembered plays on but is not added to`() {
        cacheBeginning()
        assertTrue(cache.keepOneFile("song", format(251, 3_000), fromStart = false))
        assertTrue(beginningIsCached())
        assertTrue(cache.keepOneFile("song", format(251, 3_000), fromStart = true))
        assertFalse(beginningIsCached())
    }
}
