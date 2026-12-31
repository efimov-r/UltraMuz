/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.utils

import com.blazify.music.models.MediaMetadata
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class PlaylistExporterTest {
    private fun song(
        id: String,
        title: String,
        vararg artists: String,
        seconds: Int = 180,
        album: String? = null,
    ) = MediaMetadata(
        id = id,
        title = title,
        artists = artists.map { MediaMetadata.Artist(id = null, name = it) },
        duration = seconds,
        album = album?.let { MediaMetadata.Album(id = "album", title = it) },
    )

    @Test
    fun `every song in an m3u has its link on a line other players read`() {
        val lines =
            PlaylistExporter
                .m3u(listOf(song("a", "One", "Ann", "Bob"), song("b", "Two", "Cid", seconds = -1)))
                .lines()

        assertEquals(
            listOf(
                "#EXTM3U",
                "#EXTINF:180,Ann;Bob - One",
                "https://youtube.com/watch?v=a",
                "#EXTINF:-1,Cid - Two", // no length known
                "https://youtube.com/watch?v=b",
                "",
            ),
            lines,
        )
    }

    @Test
    fun `quotes in a csv are doubled and a missing album is left empty`() {
        val lines =
            PlaylistExporter
                .csv(listOf(song("a", "Say \"Hi\"", "Ann", "Bob", album = "First"), song("b", "Two", "Cid")))
                .lines()

        assertEquals(
            listOf(
                "Title,Artist,Album,YouTube Video ID",
                "\"Say \"\"Hi\"\"\",\"Ann; Bob\",\"First\",a",
                "\"Two\",\"Cid\",\"\",b",
                "",
            ),
            lines,
        )
    }

    @Test
    fun `files on the phone are left out, as they have no link`() {
        val songs = listOf(song("a", "One", "Ann"), song("local:7", "Mine", "Ann"), song("b", "Two", "Cid"))

        assertEquals(listOf("a", "b"), PlaylistExporter.withLinks(songs).map { it.id })
    }

    @Test
    fun `a slash in the playlist's name does not make a folder`() {
        assertEquals("AC_DC.m3u", PlaylistExporter.exportFileName("AC/DC", ExportFormat.M3U))
        assertEquals("Road trip.csv", PlaylistExporter.exportFileName("Road trip", ExportFormat.CSV))
    }
}
