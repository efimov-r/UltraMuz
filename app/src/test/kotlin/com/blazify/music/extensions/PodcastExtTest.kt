/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.extensions

import com.blazify.innertube.models.Album
import com.blazify.innertube.models.Artist
import com.blazify.innertube.models.BrowseEndpoint
import com.blazify.innertube.models.EpisodeItem
import com.blazify.innertube.models.PodcastItem
import com.blazify.innertube.models.SongItem
import com.blazify.innertube.pages.HomePage
import com.blazify.innertube.pages.SearchSummary
import com.blazify.innertube.pages.SearchSummaryPage
import com.blazify.music.models.toMediaMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastExtTest {
    private fun song(id: String, isEpisode: Boolean = false) =
        SongItem(id = id, title = id, artists = emptyList(), thumbnail = "", isEpisode = isEpisode)

    private fun episode(id: String, author: String? = null, podcast: String? = null) =
        EpisodeItem(
            id = id,
            title = id,
            author = author?.let { Artist(name = it, id = null) },
            podcast = podcast?.let { Album(name = it, id = "MPSP$it") },
            thumbnail = "",
        )

    private fun podcast(id: String) =
        PodcastItem(
            id = id,
            title = id,
            author = null,
            episodeCountText = null,
            thumbnail = null,
            playEndpoint = null,
            shuffleEndpoint = null,
        )

    private fun chip(title: String, params: String) =
        HomePage.Chip(title = title, endpoint = BrowseEndpoint("FEmusic_home", params), deselectEndPoint = null)

    private fun section(title: String, vararg items: com.blazify.innertube.models.YTItem) =
        HomePage.Section(title = title, label = null, thumbnail = null, endpoint = null, items = items.toList())

    @Test
    fun `podcasts and episodes go, songs stay in their order`() {
        val items =
            listOf(
                song("a"),
                podcast("show"),
                episode("named", author = "Host", podcast = "Show"),
                episode("nobody"), // as search gives them outside English
                song("marked", isEpisode = true),
                song("b"),
            )
        assertEquals(listOf("a", "b"), items.withoutPodcasts().map { it.id })
    }

    @Test
    fun `a video card sent as an episode stays as a song`() {
        val kept = listOf(episode("clip", author = "Arijit Singh")).withoutPodcasts().single() as SongItem
        assertFalse(kept.isEpisode)
        assertEquals(listOf("Arijit Singh"), kept.artists.map { it.name })
    }

    @Test
    fun `on an artist's page every episode is one of their songs`() {
        val items =
            listOf(
                episode("clip", author = "Arijit Singh"),
                episode("talk", author = "Arijit Singh", podcast = "Show"),
                song("row", isEpisode = true),
                podcast("show"),
            )
        val songs = items.withEpisodesAsSongs()
        assertEquals(listOf("clip", "talk", "row"), songs.map { it.id })
        assertTrue(songs.all { it is SongItem && !it.isEpisode && it.album == null })
    }

    @Test
    fun `an episode is saved as an ordinary song, with no podcast for an album`() {
        val album = Album(name = "Show", id = "MPSPShow")
        assertNull(song("clip", isEpisode = true).copy(album = album).toMediaMetadata().toSongEntity().albumId)
        assertEquals("MPSPShow", song("song").copy(album = album).toMediaMetadata().toSongEntity().albumId)
    }

    @Test
    fun `the podcasts chip is told by its address, in any language`() {
        val page =
            HomePage(
                chips =
                    listOf(
                        chip("Подкасты", "ggNCSgQIDBADSgQIBxABSgQIBRAB"),
                        chip("Релакс", "ggNCSgQIDBABSgQIBxADSgQIBRAB"),
                    ),
                sections = emptyList(),
            )
        assertEquals(listOf("Релакс"), page.withoutPodcasts().chips?.map { it.title })
    }

    @Test
    fun `a section of podcasts alone goes with them`() {
        val home =
            HomePage(
                chips = null,
                sections = listOf(section("Shows", podcast("show")), section("Mixed", podcast("other"), song("a"))),
            )
        assertEquals(listOf("Mixed"), home.withoutPodcasts().sections.map { it.title })

        val search =
            SearchSummaryPage(
                listOf(
                    SearchSummary(title = "Episodes", items = listOf(episode("e", podcast = "Show"))),
                    SearchSummary(title = "Songs", items = listOf(song("a"))),
                ),
            )
        assertEquals(listOf("Songs"), search.withoutPodcasts().summaries.map { it.title })
    }
}
