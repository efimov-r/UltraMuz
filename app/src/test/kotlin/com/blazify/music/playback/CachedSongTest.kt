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
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class CachedSongTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val sound = ByteArray(30) { it.toByte() }
    private lateinit var downloads: SimpleCache

    @Before
    fun setUp() {
        downloads = SimpleCache(File(context.cacheDir, "downloads"), NoOpCacheEvictor(), StandaloneDatabaseProvider(context))
    }

    @After
    fun tearDown() = downloads.release()

    /** Saves these parts of the song, a file for each, as a long download is kept. */
    private fun save(
        vararg parts: IntRange,
        length: Long? = 30,
    ) {
        parts.forEach { part ->
            val position = part.first.toLong()
            val size = part.count().toLong()
            val hole = downloads.startReadWrite("song", position, size)
            val file = downloads.startFile("song", position, size)
            file.writeBytes(sound.sliceArray(part))
            downloads.commitFile(file, size)
            downloads.releaseHoleSpan(hole)
        }
        if (length != null) SongCache(downloads).rememberLength("song", length)
    }

    private fun CachedSong.read(
        position: Long,
        size: Int,
    ): ByteArray? {
        val buffer = ByteArray(size + 2)
        val read = readAt(position, buffer, 2, size) // not from the start of the buffer, as Android may ask
        return if (read < 0) null else buffer.copyOfRange(2, 2 + read)
    }

    @Test
    fun `a song kept in pieces reads as one file`() {
        save(0..9, 10..19, 20..29)
        CachedSong(downloads, "song").use { song ->
            assertEquals(30L, song.size)
            assertArrayEquals(sound, song.read(0, 30))
            assertNull(song.failure)
        }
    }

    @Test
    fun `it is read from any place and in any order`() {
        save(0..9, 10..19, 20..29)
        CachedSong(downloads, "song").use { song ->
            assertArrayEquals(sound.sliceArray(15..24), song.read(15, 10))
            assertArrayEquals(sound.sliceArray(25..27), song.read(25, 3)) // straight on
            assertArrayEquals(sound.sliceArray(5..11), song.read(5, 7))
            assertArrayEquals(ByteArray(0), song.read(5, 0))
        }
    }

    @Test
    fun `the end of the song is no error`() {
        save(0..29)
        CachedSong(downloads, "song").use { song ->
            assertArrayEquals(sound.sliceArray(25..29), song.read(25, 100))
            assertNull(song.read(30, 10))
            assertNull(song.read(99, 10))
            assertNull(song.failure)
        }
    }

    @Test
    fun `a missing part is an error and is remembered`() {
        save(0..9, 20..29)
        CachedSong(downloads, "song").use { song ->
            val first = assertThrows(IOException::class.java) { song.read(5, 10) }
            assertSame(first, song.failure)
            assertArrayEquals(sound.sliceArray(20..29), song.read(20, 10)) // Android may go on reading
            assertSame(first, song.failure)
        }
    }

    @Test
    fun `a piece whose file is gone is a missing part`() {
        save(0..9, 10..29)
        downloads.getCachedSpans("song").last().file!!.delete()
        CachedSong(downloads, "song").use { song ->
            assertThrows(IOException::class.java) { song.read(0, 30) }
            assertNotNull(song.failure)
        }
    }

    @Test
    fun `a song of unknown length ends where the saved part does`() {
        save(0..9, 10..19, length = null)
        CachedSong(downloads, "song").use { song ->
            assertEquals(20L, song.size)
            assertArrayEquals(sound.sliceArray(0..19), song.read(0, 100))
            assertNull(song.failure)
        }
    }

    @Test
    fun `a song that is not here is empty`() {
        CachedSong(downloads, "song").use { song ->
            assertEquals(0L, song.size)
            assertNull(song.read(0, 10))
        }
    }
}
