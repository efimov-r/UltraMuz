/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import com.blazify.music.db.entities.ArtistEntity
import com.blazify.music.db.entities.FormatEntity
import com.blazify.music.db.entities.Song
import com.blazify.music.db.entities.SongArtistMap
import com.blazify.music.db.entities.SongEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SongTagsTest {
    private fun song(
        title: String = "Song",
        artists: List<Pair<String, String>> = listOf("UC1" to "Artist"),
        album: String? = "Album",
        format: FormatEntity? = null,
    ) = Song(
        song = SongEntity(id = "id", title = title, albumId = album?.let { "MPREb_1" }, albumName = album),
        artists = artists.map { (id, name) -> ArtistEntity(id = id, name = name) },
        artistMaps = artists.mapIndexed { index, (id, _) -> SongArtistMap(songId = "id", artistId = id, position = index) },
        format = format,
    )

    private fun facts(
        artists: List<String> = listOf("Artist"),
        year: Int? = 1999,
        songCount: Int? = 12,
        number: Int? = 3,
    ) = AlbumFacts(artists, year, songCount, number)

    private fun format(
        loudnessDb: Double?,
        perceptualLoudnessDb: Double?,
    ) = FormatEntity("id", 251, "audio/webm", "opus", 130_000, 48_000, 1000, loudnessDb, perceptualLoudnessDb)

    private fun path(
        song: Song,
        facts: AlbumFacts?,
    ) = SongTags.of(song, facts).let { "${it.folder("Music")}/${it.fileName("opus")}" }

    @Test
    fun `a song goes into its album's folder with its number in front`() {
        assertEquals("Music/Artist/Album/03 Song.opus", path(song(), facts()))
    }

    @Test
    fun `numbers of a long album are all of one length`() {
        assertEquals("Music/Artist/Album/003 Song.opus", path(song(), facts(songCount = 120)))
        assertEquals("Music/Artist/Album/099 Song.opus", path(song(), facts(songCount = 100, number = 99)))
    }

    @Test
    fun `a single and a song with no album lie with the artist`() {
        assertEquals("Music/Artist/Song.opus", path(song(), facts(songCount = 1, number = 1)))
        assertEquals("Music/Artist/Song.opus", path(song(album = null), null))
        assertEquals("Music/Song.opus", path(song(album = null, artists = emptyList()), null))
    }

    @Test
    fun `an album that did not answer still has its folder`() {
        assertEquals("Music/Artist/Album/Song.opus", path(song(), null))
        assertEquals("Music/Artist/Album/Song.opus", path(song(), facts(number = null))) // a music video in place of the song
    }

    @Test
    fun `the folder is the album artist's and only the first one's`() {
        val guest = song(artists = listOf("UC2" to "Guest", "UC1" to "Artist"))
        assertEquals("Music/Artist/Album/03 Song.opus", path(guest, facts()))
        assertEquals("Music/Artist/Album/03 Song.opus", path(guest, facts(artists = listOf("Artist", "Guest"))))
        assertEquals("Music/Guest/Album/Song.opus", path(guest, null)) // nobody said whose album it is
    }

    @Test
    fun `a slash makes no folder and a dot hides nothing`() {
        val artist = listOf("UC1" to "AC/DC")
        assertEquals(
            "Music/AC_DC/_...Baby/03 Either_Or.opus",
            path(song(title = "Either/Or", artists = artist, album = "...Baby"), facts(artists = listOf("AC/DC"))),
        )
        assertEquals("Music/AC_DC/_...Baby.opus", path(song(title = "...Baby", artists = artist, album = null), null))
    }

    @Test
    fun `every player finds the usual tags`() {
        val fields =
            SongTags
                .of(
                    song(artists = listOf("UC2" to "Guest", "UC1" to "Artist")),
                    facts(artists = listOf("Artist", "Other")),
                ).fields("opus")
        assertEquals(listOf("Song"), fields["TITLE"])
        assertEquals(listOf("Guest, Artist"), fields["ARTIST"])
        assertEquals(listOf("Artist, Other"), fields["ALBUMARTIST"])
        assertEquals(listOf("Album"), fields["ALBUM"])
        assertEquals(listOf("3"), fields["TRACKNUMBER"])
        assertEquals(listOf("1999"), fields["DATE"])
        assertEquals(listOf("1999"), fields["YEAR"])
        assertFalse("YEAR" in SongTags.of(song(), facts()).fields("m4a"))
    }

    @Test
    fun `what is not known is left out`() {
        val fields = SongTags.of(song(album = null), null).fields("opus")
        assertEquals(setOf("TITLE", "ARTIST", "ALBUMARTIST", "YOUTUBE_ID", "YOUTUBE_ARTIST"), fields.keys)
        assertEquals(setOf("TITLE", "YOUTUBE_ID"), SongTags.of(song(album = null, artists = emptyList()), null).fields("opus").keys)
    }

    @Test
    fun `the song and its artists can be told from the file alone`() {
        val fields =
            SongTags
                .of(song(artists = listOf("UC1" to "Tyler, The Creator", "LAabcdefgh" to "Guest")), facts())
                .fields("m4a")
        assertEquals(listOf("id"), fields["YOUTUBE_ID"])
        assertEquals(listOf("MPREb_1"), fields["YOUTUBE_ALBUM_ID"])
        assertEquals(listOf("UC1|Tyler, The Creator", "|Guest"), fields["YOUTUBE_ARTIST"]) // LA… is the library's own ID
    }

    @Test
    fun `the loudness is one figure whichever way YouTube gave it`() {
        fun loudness(format: FormatEntity?) = SongTags.of(song(format = format), null).fields("opus")["YOUTUBE_LOUDNESS"]
        assertEquals(listOf("-9.5"), loudness(format(loudnessDb = 1.0, perceptualLoudnessDb = -9.5)))
        assertEquals(listOf("-5.5"), loudness(format(loudnessDb = 1.5, perceptualLoudnessDb = null)))
        assertEquals(null, loudness(format(null, null)))
        assertEquals(null, loudness(null))
    }
}
