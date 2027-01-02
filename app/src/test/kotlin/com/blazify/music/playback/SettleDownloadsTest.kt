/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import android.net.Uri
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.blazify.music.db.InternalDatabase
import com.blazify.music.db.MusicDatabase
import com.blazify.music.db.entities.DownloadedFile
import com.blazify.music.db.entities.SongEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId

/** The library says what is downloaded, and so do the downloads themselves. At every start they are made to agree. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SettleDownloadsTest {
    private lateinit var internal: InternalDatabase
    private lateinit var database: MusicDatabase
    private val savedAt = LocalDateTime.of(2027, 1, 2, 12, 0)

    @Before
    fun setUp() {
        internal =
            Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), InternalDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        database = MusicDatabase(internal)
        database.insert(SongEntity(id = "song", title = "Song"))
    }

    @After
    fun tearDown() = internal.close()

    private fun download(
        state: Int,
        id: String = "song",
        updatedAt: LocalDateTime = savedAt,
    ) = Download(
        DownloadRequest.Builder(id, Uri.parse(id)).build(),
        state,
        /* startTimeMs= */ 0,
        /* updateTimeMs= */ updatedAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        /* contentLength= */ 1,
        /* stopReason= */ if (state == Download.STATE_STOPPED) 1 else Download.STOP_REASON_NONE,
        /* failureReason= */ if (state == Download.STATE_FAILED) Download.FAILURE_REASON_UNKNOWN else Download.FAILURE_REASON_NONE,
    )

    /** What the library says of the songs once it was made to agree with [downloads]. */
    private fun settled(vararg downloads: Download): List<DownloadedFile> {
        runBlocking { database.settleDownloads { downloads.associateBy { it.request.id } } }
        return database.downloadedFiles()
    }

    @Test
    fun `a song brought from another phone keeps its place on record but not its file`() {
        database.upsert(DownloadedFile("song", mediaId = 7, savedAt = savedAt))
        assertEquals(listOf(DownloadedFile("song", mediaId = null, savedAt = savedAt)), settled())
        // Downloaded here, it gets a file of its own.
        database.markDownloaded("song", savedAt.plusDays(1))
        assertTrue(database.lacksFile("song"))
    }

    @Test
    fun `a downloaded song stays as it is`() {
        val file = DownloadedFile("song", mediaId = 7, savedAt = savedAt)
        database.upsert(file)
        assertEquals(listOf(file), settled(download(Download.STATE_COMPLETED, updatedAt = savedAt.plusDays(1))))
    }

    @Test
    fun `a song being downloaded anew keeps its file`() {
        val file = DownloadedFile("song", mediaId = 7, savedAt = savedAt)
        database.upsert(file)
        listOf(Download.STATE_QUEUED, Download.STATE_DOWNLOADING, Download.STATE_RESTARTING).forEach {
            assertEquals(listOf(file), settled(download(it)))
        }
    }

    @Test
    fun `a song whose download failed or was being deleted is not downloaded`() {
        listOf(Download.STATE_FAILED, Download.STATE_STOPPED, Download.STATE_REMOVING).forEach {
            database.upsert(DownloadedFile("song", mediaId = 7, savedAt = savedAt))
            assertEquals(emptyList<DownloadedFile>(), settled(download(it)))
        }
    }

    @Test
    fun `a download that finished as the app was stopped counts from the time it finished`() {
        val unknown = download(Download.STATE_COMPLETED, id = "not in the library")
        assertEquals(
            listOf(DownloadedFile("song", mediaId = null, savedAt = savedAt)),
            settled(download(Download.STATE_COMPLETED), unknown),
        )
    }
}
