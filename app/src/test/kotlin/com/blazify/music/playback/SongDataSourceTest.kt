/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class SongDataSourceTest {
    /** The song cache and the network behind it, here only counted. */
    private class Streamed : DataSource {
        var opened = 0
        var failure: IOException? = null

        override fun open(dataSpec: DataSpec): Long {
            opened++
            failure?.let { throw it }
            return 10
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int) = C.RESULT_END_OF_INPUT

        override fun addTransferListener(transferListener: TransferListener) {}

        override fun getUri(): Uri? = null

        override fun close() {}
    }

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var downloads: SimpleCache
    private val streamed = Streamed()
    private var isDownloaded = true

    @Before
    fun setUp() {
        downloads = SimpleCache(File(context.cacheDir, "downloads"), NoOpCacheEvictor(), StandaloneDatabaseProvider(context))
    }

    @After
    fun tearDown() = downloads.release()

    /** Downloads the first [saved] bytes of a song that is [length] bytes long. */
    private fun download(
        saved: Int,
        length: Long?,
    ) {
        val hole = downloads.startReadWrite("song", 0, saved.toLong())
        val file = downloads.startFile("song", 0, saved.toLong())
        file.writeBytes(ByteArray(saved))
        downloads.commitFile(file, saved.toLong())
        downloads.releaseHoleSpan(hole)
        if (length != null) SongCache(downloads).rememberLength("song", length)
    }

    /** What the player makes each time it starts the song. */
    private fun source() =
        SongDataSource(
            CacheDataSource.Factory().setCache(downloads).setCacheWriteDataSinkFactory(null).createDataSource(),
            streamed,
        ) { isDownloaded }

    private fun DataSource.openAt(position: Long) =
        open(DataSpec.Builder().setUri("song").setKey("song").setPosition(position).build())

    /** Reads on until the song ends, and says how many bytes that was. */
    private fun DataSource.readToEnd(): Int {
        val buffer = ByteArray(4)
        var total = 0
        while (true) {
            val read = read(buffer, 0, buffer.size)
            if (read == C.RESULT_END_OF_INPUT) return total
            total += read
        }
    }

    @Test
    fun `a downloaded song is read from its download alone`() {
        download(saved = 10, length = 10)
        val source = source()
        source.openAt(0)
        assertEquals(10, source.readToEnd())
        assertEquals(0, streamed.opened)
    }

    @Test
    fun `a download that finishes while the song plays is left for the next time`() {
        isDownloaded = false
        val playing = source()
        playing.openAt(0)
        playing.close()
        download(saved = 10, length = 10)
        isDownloaded = true
        playing.openAt(5)
        assertEquals(2, streamed.opened)
        val next = source()
        next.openAt(0)
        assertEquals(10, next.readToEnd())
        assertEquals(2, streamed.opened)
    }

    @Test
    fun `a song begun from its download does not go online when the download is deleted`() {
        download(saved = 10, length = 10)
        val playing = source()
        playing.openAt(0)
        playing.close()
        downloads.removeResource("song")
        isDownloaded = false
        assertThrows(FileNotFoundException::class.java) { playing.openAt(5) }
        assertEquals(0, streamed.opened)
    }

    @Test
    fun `a part missing from a download is a missing file`() {
        download(saved = 10, length = 20)
        val source = source()
        source.openAt(0)
        assertThrows(FileNotFoundException::class.java) { source.readToEnd() }
    }

    @Test
    fun `the end of a download and a jump past it do not make it damaged`() {
        download(saved = 10, length = 10)
        val source = source()
        source.openAt(10)
        assertEquals(0, source.readToEnd())
        source.close()
        assertThrows(DataSourceException::class.java) { source.openAt(11) }
    }

    @Test
    fun `an error from the network stays what it was`() {
        isDownloaded = false
        val lost = IOException("connection lost")
        streamed.failure = lost
        assertEquals(lost, assertThrows(IOException::class.java) { source().openAt(0) })
    }

    @Test
    fun `a download is whole when nothing of its length is missing`() {
        assertFalse(downloads.holdsDownload("song"))
        download(saved = 10, length = 20)
        assertFalse(downloads.holdsDownload("song"))
        SongCache(downloads).rememberLength("song", 10)
        assertTrue(downloads.holdsDownload("song"))
    }

    @Test
    fun `a download of unknown length is taken at its word`() {
        download(saved = 10, length = null)
        assertTrue(downloads.holdsDownload("song"))
    }
}
