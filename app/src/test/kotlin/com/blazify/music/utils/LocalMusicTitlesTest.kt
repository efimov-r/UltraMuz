/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.utils

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class LocalMusicTitlesTest {
    @Test
    fun `a file name loses what the download added to it`() {
        assertEquals("Sweety Tera Drama", LocalMusic.titleFromFileName("Sweety_Tera_Drama(128k)"))
        assertEquals("Song", LocalMusic.titleFromFileName("Song (Official Video)"))
        assertEquals("Song", LocalMusic.titleFromFileName("Song [320 kbps]"))
        assertEquals("Song", LocalMusic.titleFromFileName("Song [16bit]"))
    }

    @Test
    fun `brackets that only have a k in them stay`() {
        assertEquals("Song (Kygo Remix)", LocalMusic.titleFromFileName("Song (Kygo Remix)"))
        assertEquals("Song (Live in New York)", LocalMusic.titleFromFileName("Song (Live in New York)"))
    }

    @Test
    fun `a title written in the file keeps its brackets and its underscores`() {
        assertEquals("Song (Official Audio)", LocalMusic.withoutSiteNames("Song (Official Audio)"))
        assertEquals("snake_case", LocalMusic.withoutSiteNames("snake_case"))
    }

    @Test
    fun `a download site's name goes from both`() {
        assertEquals("Perfect", LocalMusic.withoutSiteNames("Perfect (mp3.pm)"))
        assertEquals("Fake A Smile", LocalMusic.withoutSiteNames("Fake A Smile - PagalNew"))
        assertEquals("Fake A Smile", LocalMusic.titleFromFileName("Fake_A_Smile - PagalNew"))
    }
}
