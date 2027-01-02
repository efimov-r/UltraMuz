/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.blazify.music.db.entities.DownloadedFile
import com.blazify.music.db.entities.SongEntity
import com.blazify.music.models.MediaMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime

/**
 * A library from a backup is tried before it takes the place of the one in use. One this build
 * cannot open is turned away, and nothing in it is erased.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class RestoredDatabaseTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val file = context.getDatabasePath(DB_NAME)

    @Before
    fun setUp() {
        val database = InternalDatabase.build(context, DB_NAME)
        try {
            runBlocking(Dispatchers.IO) { database.dao.insert(SongEntity(id = "song", title = "Liked", liked = true)) }
        } finally {
            database.close()
        }
    }

    @After
    fun tearDown() {
        context.deleteDatabase(DB_NAME)
        context.deleteDatabase(PHONE_DB_NAME)
    }

    private fun <T> raw(block: (SQLiteDatabase) -> T): T =
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use(block)

    private fun songs() =
        raw { db ->
            db.rawQuery("SELECT COUNT(*) FROM song", null).use {
                it.moveToFirst()
                it.getInt(0)
            }
        }

    @Test
    fun `a library of this build opens and is whole in its own file`() {
        assertTrue(InternalDatabase.canOpen(context, DB_NAME))
        assertEquals(0L, java.io.File("${file.path}-wal").length()) // only the file itself is restored
        assertEquals(1, songs())
    }

    @Test
    fun `the same version with other tables is turned away`() {
        raw { it.execSQL("UPDATE room_master_table SET identity_hash = 'of another build'") }
        assertFalse(InternalDatabase.canOpen(context, DB_NAME))
        assertEquals(1, songs())
    }

    @Test
    fun `a version with no way to this one is turned away, not emptied`() {
        raw { it.version = InternalDatabase.OLDEST_VERSION - 1 }
        assertFalse(InternalDatabase.canOpen(context, DB_NAME))
        assertEquals(1, songs())
    }

    /** The library in the file [name], opened for [block] and closed again. */
    private fun library(
        name: String,
        block: suspend MusicDatabase.() -> Unit,
    ) {
        val database = MusicDatabase(InternalDatabase.build(context, name))
        try {
            runBlocking(Dispatchers.IO) { database.block() }
        } finally {
            database.close()
        }
    }

    private fun MusicDatabase.download(
        id: String,
        mediaId: Long?,
    ) {
        insert(SongEntity(id = id, title = id))
        upsert(DownloadedFile(id, mediaId, savedAt))
    }

    @Test
    fun `a restored library has the downloads of this phone, and not those of the backup`() {
        library(DB_NAME) {
            download("both", mediaId = 3)
            download("elsewhere", mediaId = 7)
        }
        library(PHONE_DB_NAME) {
            download("both", mediaId = 12)
            val artist = MediaMetadata.Artist(id = "artist", name = "Artist")
            insert(MediaMetadata(id = "later", title = "Later", artists = listOf(artist), duration = 60)) {
                it.copy(liked = true, likedDate = savedAt)
            }
            upsert(DownloadedFile("later", mediaId = 7, savedAt = savedAt))
            download("no file yet", mediaId = null)
            download("an earlier backup", mediaId = null)
            InternalDatabase.keepDownloads(context, DB_NAME, current = this) { it == "no file yet" }
        }
        assertEquals(0L, java.io.File("${file.path}-wal").length()) // only the file itself is restored
        library(DB_NAME) {
            assertEquals(
                mapOf("both" to 12L, "elsewhere" to null, "later" to 7L, "no file yet" to null),
                downloadedFiles().associate { it.songId to it.mediaId },
            )
            val later = getSongByIdBlocking("later")!!
            assertEquals(listOf("Artist"), later.artists.map { it.name })
            assertFalse(later.song.liked) // the backup does not know it
            assertTrue(getSongByIdBlocking("song")!!.song.liked)
        }
    }

    private companion object {
        const val DB_NAME = "restored-test.db"
        const val PHONE_DB_NAME = "phone-test.db"
        val savedAt: LocalDateTime = LocalDateTime.of(2027, 1, 2, 12, 0)
    }
}
