/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.blazify.music.constants.SongSortType
import com.blazify.music.db.entities.DownloadedFile
import com.blazify.music.db.entities.SongEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/** Which songs are downloaded is kept in a table of its own, and everything else asks it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class DownloadedFileTest {
    private lateinit var internal: InternalDatabase
    private lateinit var database: MusicDatabase
    private val now = LocalDateTime.now()

    @Before
    fun setUp() {
        internal =
            Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), InternalDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        database = MusicDatabase(internal)
        listOf("a", "b", "c").forEach { database.insert(SongEntity(id = it, title = it)) }
    }

    @After
    fun tearDown() = internal.close()

    private fun downloaded(sortType: SongSortType = SongSortType.CREATE_DATE) =
        runBlocking { database.downloadedSongs(sortType, descending = false).first().map { it.id } }

    private fun download(
        id: String,
        savedAt: LocalDateTime,
        mediaId: Long,
    ) {
        database.markDownloaded(id, savedAt)
        database.setFile(id, mediaId)
    }

    @Test
    fun `downloads are listed in the order they were saved`() {
        download("c", now, mediaId = 1)
        download("a", now.plusMinutes(1), mediaId = 2)
        assertEquals(listOf("c", "a"), downloaded())
        database.markDownloaded("c", now.plusMinutes(2)) // downloaded anew
        assertEquals(listOf("a", "c"), downloaded())
        database.unmarkDownloaded("a")
        assertEquals(listOf("c"), downloaded())
    }

    @Test
    fun `a song with no file on this phone is in no list of downloads`() {
        download("a", now, mediaId = 1)
        database.markDownloaded("b", now.plusMinutes(1))
        SongSortType.entries.forEach { assertEquals(listOf("a"), downloaded(it)) }
        assertEquals(listOf("a"), database.downloadedSongIds())
        database.forgetFile("a")
        assertEquals(emptyList<String>(), downloaded())
        assertEquals(listOf("a", "b"), database.songsWithoutFile()) // still on record
    }

    @Test
    fun `a song written back from an older copy stays downloaded`() {
        val readBefore = database.getSongByIdBlocking("a")!!.song
        download("a", now, mediaId = 1)
        database.update(readBefore.copy(title = "New title"))
        assertEquals(listOf("a"), downloaded())
    }

    @Test
    fun `a song downloaded anew keeps its file`() {
        database.markDownloaded("a", now)
        database.markDownloaded("b", now.plusMinutes(1))
        assertEquals(listOf("a", "b"), database.songsWithoutFile())
        assertEquals(1, database.setFile("a", 7))
        database.markDownloaded("a", now.plusMinutes(2))
        assertTrue(database.isSongFile(7))
        assertFalse(database.lacksFile("a"))
        assertEquals(listOf("b"), database.songsWithoutFile())
    }

    @Test
    fun `a song deleted from the downloads takes no file`() {
        database.markDownloaded("a", now)
        database.unmarkDownloaded("a")
        assertEquals(0, database.setFile("a", 7))
        assertFalse(database.isSongFile(7))
        assertFalse(database.lacksFile("a")) // not downloaded, so there is no file to make
    }

    @Test
    fun `a song that is not in the library is passed over`() {
        database.markDownloaded("missing", now)
        assertEquals(emptyList<DownloadedFile>(), database.downloadedFiles())
    }

    @Test
    fun `a deleted song leaves no download behind`() {
        database.markDownloaded("a", now)
        database.delete(database.getSongByIdBlocking("a")!!.song)
        assertEquals(emptyList<DownloadedFile>(), database.downloadedFiles())
    }
}
