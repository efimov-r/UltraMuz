/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * An update that changes the database has to keep the library. With a step missing Room does not
 * fail, it starts the library again from empty, so only a look at what is left shows it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class DatabaseMigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @After
    fun tearDown() {
        context.deleteDatabase(DB_NAME)
    }

    private fun JSONArray.objects() = List(length()) { getJSONObject(it) }

    /** The database as a phone with that version has it, from the schema Room saved for it. */
    private fun createDatabase(version: Int, vararg rows: String) {
        val schema =
            JSONObject(File("schemas/${InternalDatabase::class.java.name}/$version.json").readText())
                .getJSONObject("database")
        val file = context.getDatabasePath(DB_NAME).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            schema.getJSONArray("entities").objects().forEach { table ->
                val name = table.getString("tableName")
                val indices = table.optJSONArray("indices")?.objects().orEmpty()
                (listOf(table) + indices).forEach {
                    db.execSQL(it.getString("createSql").replace("\${TABLE_NAME}", name))
                }
            }
            schema.getJSONArray("views").objects().forEach {
                db.execSQL(it.getString("createSql").replace("\${VIEW_NAME}", it.getString("viewName")))
            }
            schema.getJSONArray("setupQueries").let { queries ->
                repeat(queries.length()) { db.execSQL(queries.getString(it)) }
            }
            rows.forEach(db::execSQL)
            db.version = version
        }
    }

    private fun InternalDatabase.strings(query: String) =
        openHelper.writableDatabase.query(query).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }

    @Test
    fun `the library survives the unused tables going`() = runBlocking(Dispatchers.IO) {
        createDatabase(
            version = 40,
            "INSERT INTO song (id, title, duration, liked, totalPlayTime) VALUES ('song', 'Liked', 60, 1, 1000)",
            "INSERT INTO playlist (id, name) VALUES ('playlist', 'Mine')",
            "INSERT INTO playlist_song_map (playlistId, songId, position) VALUES ('playlist', 'song', 0)",
            "INSERT INTO event (songId, timestamp, playTime) VALUES ('song', 1, 1000)",
            "INSERT INTO playCount (song, year, month, count) VALUES ('song', 2026, 12, 3)",
            "INSERT INTO podcast (id, title, lastUpdateTime) VALUES ('podcast', 'Show', 1)",
            "INSERT INTO set_video_id (videoId, setVideoId) VALUES ('song', 'set')",
        )
        val database = InternalDatabase.build(context, DB_NAME)
        try {
            assertEquals(listOf("Liked"), database.strings("SELECT title FROM song WHERE liked = 1"))
            assertEquals(listOf("song"), database.strings("SELECT songId FROM playlist_song_map WHERE playlistId = 'playlist'"))
            assertEquals(listOf("song"), database.strings("SELECT songId FROM event"))
            assertEquals(
                emptyList<String>(),
                database.strings("SELECT name FROM sqlite_master WHERE name IN ('playCount', 'podcast', 'set_video_id')"),
            )
        } finally {
            database.close()
        }
    }

    private companion object {
        const val DB_NAME = "migration-test.db"
    }
}
