/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.blazify.music.db.entities.LyricsEntity
import com.blazify.music.db.entities.PlaylistEntity
import com.blazify.music.db.entities.PlaylistSongMap
import com.blazify.music.db.entities.SongEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/** Every song played saves its lyrics, so those of songs no one keeps have to go at some point. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OldLyricsTest {
    private lateinit var internal: InternalDatabase
    private lateinit var database: MusicDatabase

    @Before
    fun setUp() {
        internal =
            Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), InternalDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        database = MusicDatabase(internal)
    }

    @After
    fun tearDown() = internal.close()

    private fun saveLyrics(vararg ids: String) = ids.forEach { database.upsert(LyricsEntity(it, "Words of $it")) }

    private fun saved(vararg ids: String) =
        runBlocking { ids.filter { database.lyrics(it).first() != null } }

    @Test
    fun `only the lyrics needed last stay`() {
        saveLyrics("first", "second", "third")
        database.deleteOldLyrics(keep = 2)
        assertEquals(listOf("second", "third"), saved("first", "second", "third"))
    }

    @Test
    fun `lyrics of a song played again are not old`() {
        saveLyrics("first", "second", "third")
        database.markLyricsUsed("first")
        database.deleteOldLyrics(keep = 2)
        assertEquals(listOf("first", "third"), saved("first", "second", "third"))
    }

    @Test
    fun `songs someone keeps never lose their lyrics`() {
        val now = LocalDateTime.now()
        database.insert(SongEntity(id = "liked", title = "Liked", liked = true))
        database.insert(SongEntity(id = "library", title = "In the library", inLibrary = now))
        database.insert(SongEntity(id = "downloaded", title = "Downloaded", isDownloaded = true, dateDownload = now))
        database.insert(SongEntity(id = "listed", title = "In a playlist"))
        database.insert(SongEntity(id = "heard", title = "Only heard"))
        database.insert(SongEntity(id = "cached", title = "Only cached", dateDownload = now)) // dated by an earlier build
        database.insert(PlaylistEntity(id = "playlist", name = "Playlist"))
        database.insert(PlaylistSongMap(playlistId = "playlist", songId = "listed", position = 0))
        val all = arrayOf("liked", "library", "downloaded", "listed", "heard", "cached")
        saveLyrics(*all)
        database.deleteOldLyrics(keep = 0)
        assertEquals(listOf("liked", "library", "downloaded", "listed"), saved(*all))
    }
}
