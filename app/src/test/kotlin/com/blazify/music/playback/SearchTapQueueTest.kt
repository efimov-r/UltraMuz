/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import com.blazify.innertube.models.ArtistItem
import com.blazify.innertube.models.SongItem
import com.blazify.music.playback.queues.searchTapQueue
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class SearchTapQueueTest {
    private fun song(id: String) = SongItem(id = id, title = id, artists = emptyList(), thumbnail = "")

    private val artist =
        ArtistItem(id = "artist", title = "artist", thumbnail = null, shuffleEndpoint = null, radioEndpoint = null)

    @Test
    fun `next after a found song is the next song found`() {
        val found = listOf(song("a"), artist, song("b"), song("c"))
        val queue = searchTapQueue(title = null, found = found, tapped = song("b"))

        assertEquals(listOf("a", "b", "c"), queue.items.map { it.mediaId })
        assertEquals(1, queue.startIndex)
    }

    @Test
    fun `the top result is not played again among the songs below it`() {
        val found = listOf(song("top"), song("a"), song("top"), song("b"))
        val queue = searchTapQueue(title = null, found = found, tapped = song("b"))

        assertEquals(listOf("top", "a", "b"), queue.items.map { it.mediaId })
        assertEquals(2, queue.startIndex)
    }
}
