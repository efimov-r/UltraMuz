/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.utils

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KeptArtistPagesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() = KeptArtistPages.forget(context)

    @Test
    fun `a page opened again replaces the one kept`() {
        KeptArtistPages.write(context, "UCone", "old")
        KeptArtistPages.write(context, "UCone", "new")
        assertEquals("new", KeptArtistPages.read(context, "UCone"))
        assertNull(KeptArtistPages.read(context, "UCother"))
    }

    @Test
    fun `only the pages opened last stay`() {
        KeptArtistPages.write(context, "UCfirst", "page")
        File(context.cacheDir, "artist_pages/UCfirst").setLastModified(1_000)
        repeat(KeptArtistPages.MOST_PAGES) { KeptArtistPages.write(context, "UC$it", "page") }
        assertNull(KeptArtistPages.read(context, "UCfirst"))
        assertEquals("page", KeptArtistPages.read(context, "UC0"))
    }

    @Test
    fun `leaving the account forgets every page`() {
        KeptArtistPages.write(context, "UCone", "page")
        KeptArtistPages.forget(context)
        assertNull(KeptArtistPages.read(context, "UCone"))
    }
}
