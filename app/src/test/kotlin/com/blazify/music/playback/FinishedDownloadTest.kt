/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import androidx.media3.exoplayer.offline.Download
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FinishedDownloadTest {
    @Test
    fun `a finished download is a downloaded song`() {
        assertTrue(isFinishedDownload(Download.STATE_COMPLETED))
    }

    @Test
    fun `a download that has not all of the song yet is not`() {
        assertFalse(isFinishedDownload(Download.STATE_QUEUED))
        assertFalse(isFinishedDownload(Download.STATE_DOWNLOADING))
        assertFalse(isFinishedDownload(Download.STATE_STOPPED))
        assertFalse(isFinishedDownload(Download.STATE_FAILED))
    }

    @Test
    fun `a download being deleted or started over is not`() {
        assertFalse(isFinishedDownload(Download.STATE_REMOVING))
        assertFalse(isFinishedDownload(Download.STATE_RESTARTING))
    }

    @Test
    fun `a song nobody asked to download is not`() {
        assertFalse(isFinishedDownload(null))
    }
}
