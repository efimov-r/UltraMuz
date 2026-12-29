/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.lyrics

import com.blazify.music.db.entities.LyricsEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsFormatTest {
    @Test
    fun `synced lyrics lose their times and keep the pause between verses`() {
        val synced = "[00:01.00]One\n[00:02.00]Two\n[00:03.00]\n[00:04.00]Three"
        assertEquals("One\nTwo\n\nThree", plainLyrics(synced))
    }

    @Test
    fun `word by word lyrics become whole lines`() {
        val synced = "[00:01.00]<00:01.00>Hello <00:01.50>there\n[00:02.00]<00:02.00>Friend"
        assertEquals("Hello there\nFriend", plainLyrics(synced))
    }

    @Test
    fun `plain lyrics stay as they are`() {
        val plain = "[Verse 1]\nOne\n\nTwo"
        assertEquals(plain, plainLyrics("\n$plain\n"))
    }

    @Test
    fun `saved lyrics that say there are none have no words`() {
        assertEquals("One", LyricsEntity("id", "[00:01.00]One").words())
        assertNull(LyricsEntity("id", LyricsEntity.LYRICS_NOT_FOUND).words())
        assertNull(LyricsEntity("id", " \n").words())
    }

    @Test
    fun `each source is listed once with its text that has times`() {
        val synced = LyricsResult("LrcLib", "[00:01.00]One")
        val results =
            listOf(
                LyricsResult("LrcLib", "One"),
                LyricsResult("Paxsenix", ""),
                LyricsResult("KuGou", "Two"),
                synced,
                LyricsResult("LrcLib", "[00:02.00]Three"),
            )
        val found = lyricsBySource(results)
        assertEquals(listOf("LrcLib", "KuGou"), found.keys.toList())
        assertEquals(synced, found["LrcLib"])
    }

    @Test
    fun `a translation gets the blank lines of the original back`() {
        assertEquals("Uno\n\nDos\nTres", layOutTranslation("One\n\nTwo\nThree", "Uno\nDos\nTres"))
    }

    @Test
    fun `a line without a translation keeps its original`() {
        assertEquals("Uno\nTwo\nThree", layOutTranslation("One\nTwo\nThree", "Uno\n"))
    }
}
