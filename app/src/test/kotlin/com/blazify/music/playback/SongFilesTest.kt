/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.provider.MediaStore
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.blazify.music.db.InternalDatabase
import com.blazify.music.db.MusicDatabase
import com.blazify.music.db.entities.SongEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.LocalDateTime

/** No half of a song may stay in Music, wherever the writing stops. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SongFilesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    private lateinit var internal: InternalDatabase
    private lateinit var database: MusicDatabase
    private lateinit var downloads: SimpleCache
    private lateinit var music: FakeMusic
    private lateinit var files: SongFiles

    @Before
    fun setUp() {
        internal =
            Room.inMemoryDatabaseBuilder(context, InternalDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        database = MusicDatabase(internal)
        database.insert(SongEntity(id = "song", title = "Song"))
        database.markDownloaded("song", LocalDateTime.now())
        downloads = SimpleCache(File(context.cacheDir, "downloads"), NoOpCacheEvictor(), StandaloneDatabaseProvider(context))
        music = Robolectric.buildContentProvider(FakeMusic::class.java).create(MediaStore.AUTHORITY).get()
        files = SongFiles(context, database, downloads, DownloadFailures(context))
    }

    @After
    fun tearDown() {
        downloads.release()
        internal.close()
    }

    private fun publish(target: OutputStream = ByteArrayOutputStream()) {
        shadowOf(context.contentResolver).registerOutputStream(ContentUris.withAppendedId(collection, 1), target)
        val file = File(context.cacheDir, "song.opus").apply { writeText("sound") }
        files.publish("song", file, "Music/Artist", "Song.opus")
    }

    @Test
    fun `a file written whole is the song's and everybody sees it`() {
        val written = ByteArrayOutputStream()
        publish(written)
        assertEquals("sound", written.toString())
        assertFalse(music.isPending(1))
        assertTrue(database.isSongFile(1))
        assertFalse(database.lacksFile("song"))
    }

    @Test
    fun `a file that could not be written leaves nothing behind`() {
        val full =
            object : OutputStream() {
                override fun write(b: Int) = throw IOException("no space left")
            }
        assertThrows(IOException::class.java) { publish(full) }
        assertEquals(emptySet<Long>(), music.ids)
        assertTrue(database.lacksFile("song")) // so the next start tries again
    }

    @Test
    fun `a song deleted while its file is written leaves no file`() {
        database.unmarkDownloaded("song")
        publish()
        assertEquals(emptySet<Long>(), music.ids)
    }

    @Test
    fun `of the files left half done only one written down as a song's stays`() {
        music.add(id = 5, pending = true)
        music.add(id = 6, pending = true)
        music.add(id = 7, pending = false)
        database.setFile("song", 6)
        runBlocking { files.finishWriting(emptySet()) }
        assertEquals(setOf(6L, 7L), music.ids)
        assertFalse(music.isPending(6))
    }

    /** Stands in for Android's list of the music on the phone. */
    class FakeMusic : ContentProvider() {
        private val pending = linkedMapOf<Long, Boolean>()

        val ids: Set<Long> get() = pending.keys.toSet()

        fun isPending(id: Long) = pending.getValue(id)

        fun add(
            id: Long,
            pending: Boolean,
        ) {
            this.pending[id] = pending
        }

        override fun onCreate() = true

        override fun getType(uri: Uri): String? = null

        override fun insert(
            uri: Uri,
            values: ContentValues?,
        ): Uri {
            val id = pending.size + 1L
            pending[id] = values?.getAsInteger(MediaStore.MediaColumns.IS_PENDING) == 1
            return ContentUris.withAppendedId(uri, id)
        }

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int {
            val id = ContentUris.parseId(uri)
            if (id !in pending) return 0
            pending[id] = values?.getAsInteger(MediaStore.MediaColumns.IS_PENDING) == 1
            return 1
        }

        override fun delete(
            uri: Uri,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int = if (pending.remove(ContentUris.parseId(uri)) != null) 1 else 0

        // As Android does, it keeps quiet about unfinished files unless asked for them.
        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            queryArgs: Bundle?,
            cancellationSignal: CancellationSignal?,
        ): Cursor {
            val asked = queryArgs?.getInt(MediaStore.QUERY_ARG_MATCH_PENDING) == MediaStore.MATCH_ONLY
            return MatrixCursor(arrayOf(MediaStore.MediaColumns._ID)).apply {
                pending.filterValues { it == asked }.keys.forEach { addRow(arrayOf(it)) }
            }
        }

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor? = null
    }
}
