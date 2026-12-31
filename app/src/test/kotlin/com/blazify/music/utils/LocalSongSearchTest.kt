/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.utils

import com.blazify.innertube.models.Artist
import com.blazify.innertube.models.SongItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalSongSearchTest {
    @Test
    fun `the same length is not enough`() {
        // What the search really answers to a name nobody has heard of.
        val results = listOf(song("Test for Echo (2004 Remaster)", "Rush", 356), song("And I Love You So", "Perry Como", 200))

        assertNull(pick(results, "Long m4a changed live", "Probe", 360))
        assertNull(pick(results, "AUD-20260905-WA0099", null, 200))
    }

    @Test
    fun `the same title by somebody else is another song`() {
        val results = listOf(song("Smells Like Teen Spirit", "Nirvana", 302))

        assertNull(pick(results, "Smells Like Teen Spirit", "Школьная группа Ромашка", 301))
        assertEquals("Nirvana", pick(results, "Smells Like Teen Spirit", "Nirvana", 301))
    }

    @Test
    fun `a file named by artist and title is found either way round`() {
        val results = listOf(song("Believer - Tribute to Imagine Dragons", "2017 Billboard Masters", 204), song("Believer", "Imagine Dragons", 205))

        assertEquals("Imagine Dragons", pick(results, "Imagine Dragons - Believer", "Imagine Dragons", 204))
        assertEquals("Imagine Dragons", pick(results, "Believer - Imagine Dragons", "Believer", 204))
        assertEquals("Imagine Dragons", pick(results, "Imagine Dragons \u2013 Believer", null, 204))
        assertEquals("Imagine Dragons", pick(results, "01. Imagine Dragons - Believer", "01. Imagine Dragons", 204))
    }

    @Test
    fun `Russian names in Latin letters are the same names`() {
        val results = listOf(song("Группа крови", "Денис Майданов", 281), song("Группа крови", "Кино", 285), song("ИСКАЛА", "Земфира", 214))

        assertEquals("Кино", pick(results, "Gruppa krovi", "Kino", 286))
        assertEquals("Кино", pick(results, "Группа крови", "Кино", 286))
        assertEquals("Земфира", pick(results, "Iskala", "Zemfira", 214))
    }

    @Test
    fun `with no artist only the best known song of that name will do`() {
        val homes = listOf(song("Home", "Edward Sharpe & The Magnetic Zeros", 304), song("Home (feat. Lincoln Grace)", "Robert Grace", 214))

        assertNull(pick(homes, "Home", null, 211))
        assertEquals("Edward Sharpe & The Magnetic Zeros", pick(homes, "Home", null, 303))
        assertEquals("John Lennon", pick(listOf(song("Imagine", "John Lennon", 188)), "Imagine", null, 184))
    }

    @Test
    fun `another version is not the song itself`() {
        val results = listOf(song("Yellow (Live)", "Coldplay", 268), song("Yellow", "Karaoke Hits", 266), song("Yellow", "Coldplay", 270))

        assertEquals(270, LocalSongSearch.pick(results, "Yellow", "Coldplay", 267)?.duration)
        assertEquals(268, LocalSongSearch.pick(results, "Yellow (Live)", "Coldplay", 267)?.duration)
        assertNull(pick(results, "Yellow (Kygo Remix)", "Coldplay", 268))
    }

    @Test
    fun `a name with nothing to compare finds nothing`() {
        assertNull(pick(listOf(song("???", "!!!", 100)), "...", null, 100))
        assertNull(pick(listOf(song("???", "!!!", 100)), "...", "***", 100))
    }

    @Test
    fun `the artist is searched for once`() {
        assertEquals("Группа крови Кино", LocalSongSearch.query("Кино - Группа крови", "Кино"))
        assertEquals("Billie Jean", LocalSongSearch.query("01 - Billie Jean", null))
        assertEquals("Live Forever Oasis", LocalSongSearch.query("Oasis - Live Forever", "Oasis"))
        assertEquals("Get Lucky Daft Punk", LocalSongSearch.query("Get Lucky (feat. Pharrell Williams)", "Daft Punk"))
    }

    @Test
    fun `a tidier name is still the same song`() {
        assertTrue(LocalSongSearch.isSameSong("Bohemian Rhapsody", "Queen", "Queen - Bohemian Rhapsody", "Queen"))
        assertFalse(LocalSongSearch.isSameSong("Hello", "Adele", "Hello", null))
        assertFalse(LocalSongSearch.isSameSong("Yellow (Live)", "Coldplay", "Yellow", "Coldplay"))
    }

    private fun pick(
        results: List<SongItem>,
        title: String,
        artist: String?,
        seconds: Int,
    ) = LocalSongSearch.pick(results, title, artist, seconds)?.artists?.first()?.name

    private fun song(
        title: String,
        artist: String,
        seconds: Int,
    ) = SongItem(id = "$artist $title", title = title, artists = listOf(Artist(name = artist, id = null)), duration = seconds, thumbnail = "")
}
