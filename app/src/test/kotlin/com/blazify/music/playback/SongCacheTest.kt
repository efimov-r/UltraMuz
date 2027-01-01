/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import android.content.Context
import androidx.media3.common.C
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.PlaceholderDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.test.core.app.ApplicationProvider
import com.blazify.innertube.models.response.PlayerResponse.StreamingData.Format
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class SongCacheTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val database = StandaloneDatabaseProvider(context) // one for every cache, as in the app: two lock each other out
    private lateinit var files: SimpleCache
    private lateinit var cache: SongCache

    @Before
    fun setUp() {
        files = SimpleCache(File(context.cacheDir, "songs"), NoOpCacheEvictor(), database)
        cache = SongCache(files)
    }

    @After
    fun tearDown() = files.release()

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

    /** Puts [length] bytes of the song in the cache, as playing it for a moment does. */
    private fun save(
        length: Int,
        position: Long = 0,
        key: String = "song",
        into: SimpleCache = files,
    ) {
        val hole = into.startReadWrite(key, position, length.toLong())
        val file = into.startFile(key, position, length.toLong())
        file.writeBytes(ByteArray(length))
        into.commitFile(file, length.toLong())
        into.releaseHoleSpan(hole)
    }

    @Test
    fun `the same file goes on from what is cached`() {
        cache.keepOneFile("song", format(251, 3_000), fromStart = true)
        save(10)
        assertTrue(cache.keepOneFile("song", format(251, 3_000), fromStart = true))
        assertTrue(cache.keepOneFile("song", format(251, null), fromStart = false)) // the length is left out now and then
        assertTrue(cache.hasStart("song"))
    }

    @Test
    fun `part of another file is dropped when the song starts`() {
        cache.keepOneFile("song", format(140, 2_000), fromStart = true)
        save(10)
        assertTrue(cache.keepOneFile("song", format(251, 3_000), fromStart = true))
        assertFalse(cache.hasStart("song"))
        save(10)
        assertTrue(cache.keepOneFile("song", format(251, 3_000), fromStart = false)) // the new file is remembered
    }

    @Test
    fun `another file cannot take over part way through`() {
        cache.keepOneFile("song", format(140, 2_000), fromStart = true)
        save(10)
        assertFalse(cache.keepOneFile("song", format(251, 3_000), fromStart = false))
    }

    @Test
    fun `audio cached before files were remembered plays on but is not added to`() {
        save(10)
        assertTrue(cache.keepOneFile("song", format(251, 3_000), fromStart = false))
        assertTrue(cache.hasStart("song"))
        assertTrue(cache.keepOneFile("song", format(251, 3_000), fromStart = true))
        assertFalse(cache.hasStart("song"))
    }

    @Test
    fun `a song is whole once all of its own file is here`() {
        cache.keepOneFile("song", format(251, 30), fromStart = true)
        save(10)
        assertFalse(cache.isWhole("song"))
        save(20, position = 10)
        assertTrue(cache.isWhole("song"))
        assertFalse(cache.isWhole("never played"))
    }

    @Test
    fun `a length that comes later completes the song`() {
        cache.keepOneFile("song", format(251, null), fromStart = true)
        save(10)
        assertNull(cache.lengthOf("song"))
        assertFalse(cache.isWhole("song"))
        cache.keepOneFile("song", format(251, 10), fromStart = false)
        assertTrue(cache.isWhole("song"))
    }

    @Test
    fun `the length the server told is used when YouTube left it out`() {
        cache.keepOneFile("song", format(251, null), fromStart = true)
        save(10)
        cache.rememberLength("song", 10)
        assertEquals(10L, cache.lengthOf("song"))
        assertTrue(cache.isWhole("song"))
    }

    @Test
    fun `a read to the end needs everything up to the end`() {
        val toTheEnd = C.LENGTH_UNSET.toLong()
        cache.keepOneFile("song", format(251, 30), fromStart = true)
        save(20)
        assertFalse(cache.holds("song", 0, toTheEnd))
        assertTrue(cache.holds("song", 0, 20))
        save(10, position = 20)
        assertTrue(cache.holds("song", 0, toTheEnd))
        assertTrue(cache.holds("song", 25, toTheEnd))
        assertFalse(cache.holds("song", 30, toTheEnd)) // past the end there is nothing
    }

    @Test
    fun `a read from the very end of a song ends there without going online`() {
        save(10)
        cache.rememberLength("song", 10)
        // Opening the placeholder throws, as the network would without a connection. The player reads
        // downloads with the same class, and asks for them without looking at the position first.
        val source = cache.dataSource(PlaceholderDataSource.FACTORY, write = false).createDataSource()
        source.open(DataSpec.Builder().setUri("song").setKey("song").setPosition(10).build())
        assertEquals(C.RESULT_END_OF_INPUT, source.read(ByteArray(1), 0, 1))
        source.close()
    }

    @Test
    fun `the file is remembered again when the cache let go of the song`() {
        cache.keepOneFile("song", format(251, 10), fromStart = true)
        save(10)
        cache.remove("song")
        assertNull(cache.lengthOf("song"))
        cache.keepOneFile("song", format(251, 10), fromStart = false)
        save(10)
        assertTrue(cache.isWhole("song"))
    }

    /** Puts all of a short song in the cache, as saving it ahead does. */
    private fun saveWhole(id: String) {
        cache.keepOneFile(id, format(251, 10), fromStart = true)
        save(10, key = id)
    }

    @Test
    fun `songs played to their end are listed, the latest first`() {
        listOf("first", "second", "saved ahead").forEach(::saveWhole)
        cache.markPlayed("first", at = 1_000)
        cache.markPlayed("second", at = 2_000)
        assertEquals(listOf("second", "first"), cache.played())
        cache.markPlayed("first", at = 3_000) // heard again: it keeps its place
        assertEquals(listOf("second", "first"), cache.played())
    }

    @Test
    fun `a song that is not whole is not listed`() {
        cache.keepOneFile("song", format(251, 30), fromStart = true)
        save(10)
        cache.markPlayed("song")
        save(20, position = 10)
        assertTrue(cache.isWhole("song"))
        assertTrue(cache.played().isEmpty())
    }

    @Test
    fun `the note goes with the audio`() {
        saveWhole("song")
        cache.markPlayed("song")
        cache.remove("song")
        assertTrue(cache.played().isEmpty())
        saveWhole("song")
        assertTrue(cache.played().isEmpty()) // saved again, not heard yet
    }

    @Test
    fun `a song removed from the cache leaves the list on screen`() {
        saveWhole("song")
        cache.markPlayed("song")
        val lists =
            runBlocking {
                withTimeout(10_000) {
                    cache.playedSongs
                        .onEach { if (it.isNotEmpty()) cache.remove("song") }
                        .take(2)
                        .toList()
                }
            }
        assertEquals(listOf(listOf("song"), emptyList()), lists)
    }

    @Test
    fun `a full cache lets go of another song before the one kept longer`() {
        val full = SimpleCache(File(context.cacheDir, "full"), LeastRecentlyUsedCacheEvictor(30), database)
        try {
            save(10, key = "playing", into = full)
            save(10, position = 10, key = "playing", into = full)
            Thread.sleep(5) // the cache goes by the clock
            save(10, key = "newer", into = full)
            Thread.sleep(5)
            SongCache(full).keepLonger("playing")
            Thread.sleep(5)
            save(10, key = "saved ahead", into = full)
            assertTrue(full.isCached("playing", 0, 20))
            assertFalse(full.isCached("newer", 0, 10))
        } finally {
            full.release()
        }
    }

    @Test
    fun `the last-resort copy is not listed as a song and goes with it`() {
        save(10, key = cache.progressiveKey("song"))
        assertTrue(cache.ids.isEmpty())
        cache.remove("song")
        assertEquals(0L, cache.size)
    }
}
