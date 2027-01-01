/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.blazify.music.db.entities.SongEntity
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

    private companion object {
        const val DB_NAME = "restored-test.db"
    }
}
