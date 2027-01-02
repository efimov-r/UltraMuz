/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** One message speaks for all the songs that failed, and gives a full phone as the reason only when it is. */
class DownloadFailuresTest {
    private val offline = IOException("timeout")

    /** As Android words it, inside the error of whatever was writing. */
    private val full = IOException("could not write", IOException("write failed: ENOSPC (No space left on device)"))

    @Test
    fun `a full phone is known before the writing and in the middle of it`() {
        assertTrue(isOutOfRoom(NoRoomException("1 byte free")))
        assertTrue(isOutOfRoom(IOException(NoRoomException("1 byte free"))))
        assertTrue(isOutOfRoom(full))
    }

    @Test
    fun `any other error is not taken for a full phone`() {
        assertFalse(isOutOfRoom(offline))
        assertFalse(isOutOfRoom(IOException()))
        assertFalse(isOutOfRoom(null))
    }

    @Test
    fun `songs that fail one after another make one message`() {
        val songs = FailedSongs().plus("a", offline, "First").plus("b", null, "Second").plus("c", offline, "Third")
        assertEquals(3, songs.count)
        assertEquals("First, Second, Third", songs.titles)
        assertFalse(songs.noRoom)
    }

    @Test
    fun `a song that fails again counts once, with its latest reason`() {
        val songs = FailedSongs().plus("a", full, "First").plus("a", offline, "First")
        assertEquals(1, songs.count)
        assertFalse(songs.noRoom)
    }

    @Test
    fun `a full phone is the reason while any song failed for it`() {
        val songs = FailedSongs().plus("a", offline, "First").plus("b", full, "Second")
        assertTrue(songs.noRoom)
        assertFalse(songs.minus("b").noRoom)
    }

    @Test
    fun `nothing is left to say when the last song is asked for again`() {
        assertEquals(FailedSongs(), FailedSongs().plus("a", offline, "First").minus("a"))
    }
}
