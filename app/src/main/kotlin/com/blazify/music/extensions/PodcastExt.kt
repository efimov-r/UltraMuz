/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.extensions

import com.blazify.innertube.models.EpisodeItem
import com.blazify.innertube.models.PodcastItem
import com.blazify.innertube.models.SongItem
import com.blazify.innertube.models.YTItem
import com.blazify.innertube.pages.ArtistPage
import com.blazify.innertube.pages.BrowseResult
import com.blazify.innertube.pages.HomePage
import com.blazify.innertube.pages.SearchSummaryPage

/** The podcasts' own number, chosen, among the categories a Home chip's address lists. See [isPodcasts]. */
private const val PODCASTS_CHOSEN = "SgQIDBAD"

/**
 * Leaves out podcasts and their episodes. The app is for music and has no page for them, but
 * YouTube still mixes them into Home, the moods and search.
 *
 * Signed in, YouTube can send a music video's card as an episode's. An episode names its podcast,
 * or nobody at all, so a card that names who made it and no podcast is a video: it stays, as a song.
 */
fun List<YTItem>.withoutPodcasts(): List<YTItem> =
    mapNotNull { item ->
        when (item) {
            is PodcastItem -> null
            is EpisodeItem -> item.takeIf { it.podcast == null && it.author != null }?.asPlainSong()
            is SongItem -> item.takeUnless { it.isEpisode }
            else -> item
        }
    }

/**
 * The same for an artist's own page and lists, where what comes marked as an episode is nearly
 * always one of their videos. Left an episode, it went to the saved episodes instead of Liked, was
 * missing from the downloads and never started a radio.
 */
fun List<YTItem>.withEpisodesAsSongs(): List<YTItem> =
    mapNotNull { item ->
        when (item) {
            is PodcastItem -> null
            is EpisodeItem -> item.asPlainSong()
            is SongItem -> if (item.isEpisode) item.asPlainSong() else item
            else -> item
        }
    }

private fun EpisodeItem.asPlainSong() = asSongItem().asPlainSong()

/** What stands as an episode's album is its podcast, which View album could not open. */
private fun SongItem.asPlainSong() = copy(album = null, isEpisode = false)

/** The page with its videos as songs, and without a section that held only podcasts. */
fun ArtistPage.withEpisodesAsSongs(): ArtistPage =
    copy(
        sections = sections.mapNotNull { section ->
            section.copy(items = section.items.withEpisodesAsSongs()).takeIf { it.items.isNotEmpty() }
        },
    )

/** The page without podcasts, their chip, and the sections that held nothing else. */
fun HomePage.withoutPodcasts(): HomePage =
    copy(
        chips = chips?.filterNot { it.isPodcasts() },
        sections = sections.mapNotNull { section ->
            section.copy(items = section.items.withoutPodcasts()).takeIf { it.items.isNotEmpty() }
        },
    )

/**
 * Whether this is Home's Podcasts chip. Its title comes in the listener's language, so it is told
 * by its address: every chip lists all the categories by number, each with a mark, and only the
 * chip's own has the mark of the chosen one. Podcasts are number 12.
 */
private fun HomePage.Chip.isPodcasts(): Boolean =
    endpoint?.params?.contains(PODCASTS_CHOSEN) == true || title.contains("podcast", ignoreCase = true)

/** The page without podcasts, and without a section that held nothing else. */
fun BrowseResult.withoutPodcasts(): BrowseResult =
    copy(
        items = items.mapNotNull { section ->
            section.copy(items = section.items.withoutPodcasts()).takeIf { it.items.isNotEmpty() }
        },
    )

/** The results without podcasts, and without a section that held nothing else. */
fun SearchSummaryPage.withoutPodcasts(): SearchSummaryPage =
    copy(
        summaries = summaries.mapNotNull { summary ->
            summary.copy(items = summary.items.withoutPodcasts()).takeIf { it.items.isNotEmpty() }
        },
    )
