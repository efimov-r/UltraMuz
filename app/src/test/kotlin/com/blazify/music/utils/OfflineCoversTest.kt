package com.blazify.music.utils

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import coil3.disk.DiskCache
import coil3.disk.directory
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class OfflineCoversTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val covers = File(context.filesDir, "covers")

    @Before
    fun setUp() {
        covers.deleteRecursively()
        covers.mkdirs()
    }

    private fun address(name: String) = "https://lh3.googleusercontent.com/$name=w544-h544"

    private fun keep(name: String) = File(covers, OfflineCovers.key(address(name))).apply { writeText(name) }

    @Test
    fun `every size of a cover is the same saved picture`() {
        val base = "https://lh3.googleusercontent.com/abcDEF123"
        assertEquals(OfflineCovers.key("$base=w60-h60-l90-rj"), OfflineCovers.key("$base=w544-h544-p-l90-rj"))
        assertEquals(OfflineCovers.key("https://yt3.ggpht.com/xyz=s88"), OfflineCovers.key("https://yt3.ggpht.com/xyz=s88-s544"))
    }

    @Test
    fun `a video picture is known by its address without the query`() {
        assertEquals(
            OfflineCovers.key("https://i.ytimg.com/vi/abc/hqdefault.jpg"),
            OfflineCovers.key("https://i.ytimg.com/vi/abc/hqdefault.jpg?sqp=xyz&rs=123"),
        )
    }

    @Test
    fun `different covers stay apart`() {
        assertNotEquals(OfflineCovers.key(address("one")), OfflineCovers.key(address("two")))
    }

    @Test
    fun `a cover goes with the last song that needs it`() {
        val one = OfflineCovers.key(address("one"))
        val two = OfflineCovers.key(address("two"))
        assertEquals(emptyList<String>(), OfflineCovers.leftOver(listOf(one), listOf(address("one"), address("one")))) // two songs of an album
        assertEquals(listOf(two), OfflineCovers.leftOver(listOf(one, two), listOf(address("one"))))
        assertEquals(listOf("$one.part"), OfflineCovers.leftOver(listOf(one, "$one.part"), listOf(address("one"))))
    }

    @Test
    fun `only the covers of saved songs stay`() = runBlocking {
        val saved = keep("saved")
        val gone = keep("gone")
        OfflineCovers.keepOnly(context) { listOf(address("saved")) }
        assertTrue(saved.exists())
        assertFalse(gone.exists())
    }

    @Test
    fun `a cover saved while the library is being read stays`() = runBlocking {
        lateinit var late: File
        OfflineCovers.keepOnly(context) {
            late = keep("late")
            emptyList()
        }
        assertTrue(late.exists())
    }

    @Test
    fun `nothing is deleted when the library cannot be read`() = runBlocking {
        val saved = keep("saved")
        OfflineCovers.keepOnly(context) { error("the library is closed") }
        assertTrue(saved.exists())
    }

    @Test
    fun `a cover the player has shown is taken from the image cache`() {
        val images =
            DiskCache
                .Builder()
                .directory(File(context.cacheDir, "images"))
                .maxSizeBytes(1024 * 1024)
                .build()
        val target = File(covers, "picture")
        images.openEditor("shown")!!.run {
            data.toFile().writeText("picture")
            metadata.toFile().writeText("")
            commit()
        }
        assertTrue(OfflineCovers.copyFrom(images, "shown", target))
        assertEquals("picture", target.readText())
        assertFalse(OfflineCovers.copyFrom(images, "never shown", target))
        images.shutdown()
    }
}
