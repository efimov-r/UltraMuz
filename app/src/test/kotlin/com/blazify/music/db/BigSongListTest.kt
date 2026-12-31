/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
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

/**
 * Thousands of liked and downloaded songs. The library cards used to read every one of them, which
 * helped run a phone out of memory (#70): they ask for a count and a few covers instead.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BigSongListTest {
    private lateinit var internal: InternalDatabase
    private lateinit var database: MusicDatabase

    @Before
    fun setUp() {
        internal =
            Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), InternalDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        database = MusicDatabase(internal)
        internal.runInTransaction {
            val now = LocalDateTime.now()
            repeat(SONGS) { i ->
                database.insert(
                    SongEntity(
                        id = "song$i",
                        title = "Song $i",
                        isDownloaded = true,
                        dateDownload = now.plusSeconds(i.toLong()),
                        liked = true,
                        likedDate = now,
                        thumbnailUrl = "https://example.com/$i.jpg",
                    ),
                )
            }
        }
    }

    @After
    fun tearDown() = internal.close()

    @Test
    fun `the library cards get their count and four covers`() = runBlocking {
        assertEquals(SONGS, database.likedSongsCount().first())
        assertEquals(4, database.downloadedSongThumbnails().first().size)
    }

    @Test
    fun `a long list keeps the order it was asked in`() = runBlocking {
        val latestFirst = List(SONGS) { "song${SONGS - 1 - it}" }
        assertEquals(latestFirst, database.songsInOrder(latestFirst + "not saved").first().map { it.id })
    }

    private companion object {
        const val SONGS = 2000
    }
}
