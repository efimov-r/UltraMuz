/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.blazify.innertube.models.Album
import com.blazify.innertube.models.AlbumItem
import com.blazify.innertube.models.Artist
import com.blazify.innertube.models.SongItem
import com.blazify.innertube.pages.AlbumPage
import com.blazify.music.db.InternalDatabase
import com.blazify.music.db.MusicDatabase
import com.blazify.music.db.entities.Song
import com.blazify.music.db.entities.SongEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class AlbumLookupTest {
    private lateinit var internal: InternalDatabase
    private lateinit var database: MusicDatabase
    private val asked = mutableListOf<String>()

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

    private fun page(
        albumId: String,
        songs: List<Pair<String, String>>,
    ) = AlbumPage(
        album =
            AlbumItem(
                browseId = albumId,
                playlistId = "list",
                title = "Album",
                // Against the alphabet and the order of the IDs: only the album's own order is right.
                artists = listOf(Artist("Zed", "UC9"), Artist("Abe", "UC1")),
                year = 1999,
                thumbnail = "cover",
            ),
        songs =
            songs.map { (id, title) ->
                SongItem(id = id, title = title, artists = listOf(Artist("Zed", "UC9")), duration = 100, thumbnail = "cover")
            },
        otherVersions = emptyList(),
    )

    private fun lookup(answer: Result<AlbumPage>) =
        AlbumLookup(database) {
            asked += it
            answer
        }

    private fun song(
        id: String,
        title: String = id,
        albumId: String? = "album",
    ) = Song(SongEntity(id = id, title = title, albumId = albumId, albumName = "Album"), artists = emptyList())

    @Test
    fun `an album opened in the app is not asked about again`() =
        runBlocking {
            database.insert(page("album", listOf("a" to "A", "b" to "B")))
            val facts = lookup(Result.failure(IOException())).find(song("b"))
            assertEquals(AlbumFacts(listOf("Zed", "Abe"), 1999, songCount = 2, number = 2), facts)
            assertEquals(emptyList<String>(), asked)
        }

    @Test
    fun `the songs of one album are asked about once`() =
        runBlocking {
            val lookup = lookup(Result.success(page("album", listOf("a" to "A", "b" to "B"))))
            assertEquals(1, lookup.find(song("a"))?.number)
            assertEquals(AlbumFacts(listOf("Zed", "Abe"), 1999, songCount = 2, number = 2), lookup.find(song("b")))
            assertEquals(listOf("album"), asked)
            assertNull(database.getSongByIdBlocking("a")) // nothing is written to the library
        }

    @Test
    fun `a song under another ID is found by its title unless two are called the same`() {
        val page = page("album", listOf("a" to "Intro", "b" to "Song", "c" to "Intro"))
        assertEquals(2, page.factsFor(song("other", "song")).number)
        assertEquals(3, page.factsFor(song("c", "Intro")).number)
        assertNull(page.factsFor(song("other", "Intro")).number)
        assertNull(page.factsFor(song("other", "Song (Official Video)")).number)
    }

    @Test
    fun `without an answer what the library knows is used`() =
        runBlocking {
            database.insert(page("album", listOf("a" to "A", "b" to "B")))
            val lookup = lookup(Result.failure(IOException()))
            // The album is in the library, and this song of it is not on its list.
            assertEquals(AlbumFacts(listOf("Zed", "Abe"), 1999, songCount = 2, number = null), lookup.find(song("video")))
            assertNull(lookup.find(song("x", albumId = "unknown")))
            assertEquals(listOf("album", "unknown"), asked)
        }

    @Test
    fun `a song with no album asks nothing`() =
        runBlocking {
            assertNull(lookup(Result.failure(IOException())).find(song("a", albumId = null)))
            assertEquals(emptyList<String>(), asked)
        }

    private fun songLookup(answer: Result<SongItem?>) =
        AlbumLookup(
            database,
            fetchSong = {
                asked += it
                answer
            },
        )

    private fun answer(album: Album?) =
        SongItem(id = "a", title = "A", artists = listOf(Artist("Zed", "UC9")), album = album, thumbnail = "cover")

    private val single = Song(SongEntity(id = "a", title = "A"), artists = emptyList())

    @Test
    fun `a song that came without its album gets it from YouTube`() =
        runBlocking {
            database.insert(single.song)
            val found = songLookup(Result.success(answer(Album("25", "album")))).withAlbum(single)
            assertEquals(single.song.copy(albumId = "album", albumName = "25"), found.song)
            assertEquals(listOf("a"), asked)
            assertNull(database.getSongByIdBlocking("a")?.song?.albumId) // nothing is written to the library
        }

    @Test
    fun `a song stays as it is when YouTube names no album or does not answer`() =
        runBlocking {
            listOf(Result.success(answer(null)), Result.success(null), Result.failure(IOException())).forEach {
                assertEquals(single, songLookup(it).withAlbum(single))
            }
        }

    @Test
    fun `neither a song with an album nor a music video is asked about`() =
        runBlocking {
            val lookup = songLookup(Result.success(answer(Album("Other", "other"))))
            val video = single.copy(song = single.song.copy(isVideo = true))
            assertEquals(song("a"), lookup.withAlbum(song("a")))
            assertEquals(video, lookup.withAlbum(video))
            assertEquals(emptyList<String>(), asked)
        }
}
