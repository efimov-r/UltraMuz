/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import com.blazify.music.db.daos.SpeedDialDao
import com.blazify.music.db.entities.AlbumArtistMap
import com.blazify.music.db.entities.AlbumEntity
import com.blazify.music.db.entities.ArtistEntity
import com.blazify.music.db.entities.DownloadedFile
import com.blazify.music.db.entities.Event
import com.blazify.music.db.entities.FormatEntity
import com.blazify.music.db.entities.LyricsEntity
import com.blazify.music.db.entities.PlaylistEntity
import com.blazify.music.db.entities.PlaylistSongMap
import com.blazify.music.db.entities.PlaylistSongMapPreview
import com.blazify.music.db.entities.RecognitionHistory
import com.blazify.music.db.entities.RelatedSongMap
import com.blazify.music.db.entities.SearchHistory
import com.blazify.music.db.entities.SongAlbumMap
import com.blazify.music.db.entities.SongArtistMap
import com.blazify.music.db.entities.SongEntity
import com.blazify.music.db.entities.SortedSongAlbumMap
import com.blazify.music.db.entities.SortedSongArtistMap
import com.blazify.music.db.entities.SpeedDialItem
import com.blazify.music.models.toMediaMetadata
import timber.log.Timber
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.blazify.music.utils.reportException

class MusicDatabase(
    private val delegate: InternalDatabase,
) : DatabaseDao by delegate.dao {
    val speedDialDao: SpeedDialDao
        get() = delegate.speedDialDao

    val openHelper: SupportSQLiteOpenHelper
        get() = delegate.openHelper

    /**
     * Both of these hand the work to another thread and return at once, which
     * means the caller's own try/catch is already finished by the time the work
     * runs and cannot protect it. Nothing else was protecting it either, so any
     * mistake inside any of the roughly forty of these blocks in the app took
     * the whole app down from a background thread, with the crash pointing at
     * the database rather than at whatever was wrong.
     *
     * A failed write is worth reporting and surviving, not dying for. It is
     * logged and reported here instead so the next one is diagnosable.
     */
    fun query(block: MusicDatabase.() -> Unit) =
        with(delegate) {
            queryExecutor.execute {
                runCatching { block(this@MusicDatabase) }
                    .onFailure { onBackgroundWorkFailed("query", it) }
            }
        }

    fun transaction(block: MusicDatabase.() -> Unit) =
        with(delegate) {
            transactionExecutor.execute {
                runCatching { runInTransaction { block(this@MusicDatabase) } }
                    .onFailure { onBackgroundWorkFailed("transaction", it) }
            }
        }

    private fun onBackgroundWorkFailed(what: String, error: Throwable) {
        Timber.tag("MusicDatabase").e(error, "database %s failed", what)
        runCatching { reportException(Exception("database $what failed", error)) }
    }

    suspend fun withTransaction(block: suspend MusicDatabase.() -> Unit) =
        with(delegate) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runInTransaction {
                    kotlinx.coroutines.runBlocking {
                        block(this@MusicDatabase)
                    }
                }
            }
        }

    fun close() = delegate.close()
}

@Database(
    entities = [
        SongEntity::class,
        ArtistEntity::class,
        AlbumEntity::class,
        PlaylistEntity::class,
        SongArtistMap::class,
        SongAlbumMap::class,
        AlbumArtistMap::class,
        PlaylistSongMap::class,
        SearchHistory::class,
        FormatEntity::class,
        LyricsEntity::class,
        Event::class,
        RelatedSongMap::class,
        RecognitionHistory::class,
        SpeedDialItem::class,
        DownloadedFile::class,
    ],
    views = [
        SortedSongArtistMap::class,
        SortedSongAlbumMap::class,
        PlaylistSongMapPreview::class,
    ],
    version = 40,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class InternalDatabase : RoomDatabase() {
    abstract val dao: DatabaseDao
    abstract val speedDialDao: SpeedDialDao

    companion object {
        const val DB_NAME = "song.db"

        /**
         * The version UltraMuz started from. Nothing upgrades an older database, so a backup of
         * one cannot be restored: the app could not open it.
         */
        const val OLDEST_VERSION = 40

        /**
         * Whether the library in the file [dbName] opens in this build. Its version alone does not
         * tell: a backup with the same version but other tables was restored without a word, and
         * the app then crashed at every start until its data was cleared.
         */
        fun canOpen(
            context: Context,
            dbName: String,
        ): Boolean {
            val database = build(context, dbName)
            return try {
                database.openHelper.writableDatabase
                true
            } catch (e: Exception) {
                Timber.tag("MusicDatabase").w(e, "$dbName cannot be opened")
                false
            } finally {
                // Closing also moves what opening wrote from the WAL file into the database itself.
                database.close()
            }
        }

        /**
         * Carries the downloads of this phone from the library in use, [current], over to the restored
         * one in the file [dbName]. The songs and their files are still here, whatever the backup
         * says: songs downloaded after it was made would be missing from Downloads.
         *
         * Files known only to the backup are forgotten. Their numbers are of another phone, or of
         * files deleted since, and any other file may have such a number here. Their songs stay on
         * record as downloaded once.
         */
        suspend fun keepDownloads(
            context: Context,
            dbName: String,
            current: MusicDatabase,
            isDownloaded: (String) -> Boolean,
        ) {
            // Without a file and without a download, it is only on record from an earlier backup.
            val files = current.downloadedFiles().filter { it.mediaId != null || isDownloaded(it.songId) }
            val songs = current.getSongsByIds(files.map { it.songId })
            val restored = MusicDatabase(build(context, dbName))
            try {
                restored.withTransaction {
                    forgetAllFiles()
                    songs.forEach { song ->
                        // Not liked and not in the library, for the backup does not know it.
                        insert(song.toMediaMetadata()) {
                            it.copy(isUploaded = song.song.isUploaded, uploadEntityId = song.song.uploadEntityId)
                        }
                        song.format?.let { upsert(it) }
                    }
                    files.forEach { upsert(it) }
                }
            } finally {
                // Closing also moves the changes from the WAL file into the database itself.
                restored.close()
            }
        }

        /**
         * Reads the SQLite user_version pragma from a database file without
         * involving Room. Returns -1 if the file cannot be read.
         */
        fun readDatabaseVersion(dbPath: String): Int {
            return try {
                val file = File(dbPath)
                if (!file.exists()) return -1
                android.database.sqlite.SQLiteDatabase.openDatabase(
                    dbPath,
                    null,
                    android.database.sqlite.SQLiteDatabase.OPEN_READONLY,
                ).use { rawDb ->
                    rawDb.version
                }
            } catch (e: Exception) {
                Timber.tag("MusicDatabase").e(e, "Failed to read database version from $dbPath")
                -1
            }
        }

        fun build(
            context: Context,
            dbName: String = DB_NAME,
            withPragmaCallback: Boolean = true,
        ): InternalDatabase {
            // No fallbackToDestructiveMigration(): with a migration forgotten it would empty the
            // library without a word. Now the app does not start, and the library is still there.
            val builder = Room
                .databaseBuilder(context, InternalDatabase::class.java, dbName)
                .openHelperFactory(BackupBeforeMigrationFactory(context, dbName))
                .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
                .setTransactionExecutor(
                    java.util.concurrent.Executors
                        .newFixedThreadPool(4),
                ).setQueryExecutor(
                    java.util.concurrent.Executors
                        .newFixedThreadPool(4),
                )

            if (withPragmaCallback) {
                builder.addCallback(
                    object : RoomDatabase.Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            applyPragmaSettings(db)
                        }

                        override fun onOpen(db: SupportSQLiteDatabase) {
                            super.onOpen(db)
                            applyPragmaSettings(db)
                        }
                    },
                )
            }

            return builder.build()
        }

        fun newInstance(context: Context): MusicDatabase =
            MusicDatabase(delegate = build(context))

        fun newInternalDatabaseInstance(context: Context, dbName: String = DB_NAME): InternalDatabase =
            build(context, dbName)

    }
}

private fun applyPragmaSettings(db: SupportSQLiteDatabase) {
    try {
        db.query("PRAGMA busy_timeout = 60000").close()
        db.query("PRAGMA cache_size = -16000").close()
        db.query("PRAGMA wal_autocheckpoint = 1000").close()
        db.query("PRAGMA synchronous = NORMAL").close()
    } catch (e: Exception) {
        Timber.tag("MusicDatabase").e(e, "Failed to set PRAGMA settings")
    }
}

private fun backupDatabase(
    context: Context,
    dbName: String,
): File? {
    val dbFile = context.getDatabasePath(dbName)
    if (!dbFile.exists()) return null

    val timestamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
    val backupDir = File(context.filesDir, "database_backups").apply { mkdirs() }
    val backupBase = File(backupDir, "${dbName}_backup_$timestamp")

    fun copyFile(
        src: File,
        dst: File,
    ): Boolean =
        try {
            src.inputStream().use { input ->
                dst.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            true
        } catch (e: Exception) {
            Timber.tag("DatabaseBackup").e(e, "Failed to copy ${src.name}")
            false
        }

    val success = copyFile(dbFile, File("$backupBase.db"))
    if (success) {
        File("${dbFile.absolutePath}-wal").takeIf { it.exists() }?.let {
            copyFile(it, File("$backupBase.db-wal"))
        }
        File("${dbFile.absolutePath}-shm").takeIf { it.exists() }?.let {
            copyFile(it, File("$backupBase.db-shm"))
        }
        Timber.tag("DatabaseBackup").i("Backed up database to $backupBase.db")
    }
    return if (success) File("$backupBase.db") else null
}

private class BackupBeforeMigrationFactory(
    private val context: Context,
    private val dbName: String,
    private val delegate: SupportSQLiteOpenHelper.Factory =
        androidx.sqlite.db.framework
            .FrameworkSQLiteOpenHelperFactory(),
) : SupportSQLiteOpenHelper.Factory {
    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper {
        val wrappedCallback = BackupCallback(context, configuration.callback, dbName)
        val wrappedConfig = SupportSQLiteOpenHelper.Configuration.builder(configuration.context)
            .name(configuration.name)
            .callback(wrappedCallback)
            .noBackupDirectory(configuration.useNoBackupDirectory)
            .allowDataLossOnRecovery(configuration.allowDataLossOnRecovery)
            .build()
        return delegate.create(wrappedConfig)
    }
}

private class BackupCallback(
    private val context: Context,
    private val delegate: SupportSQLiteOpenHelper.Callback,
    private val dbName: String,
) : SupportSQLiteOpenHelper.Callback(delegate.version) {
    override fun onCreate(db: SupportSQLiteDatabase) {
        applyPragmaSettings(db)
        delegate.onCreate(db)
    }

    override fun onUpgrade(
        db: SupportSQLiteDatabase,
        oldVersion: Int,
        newVersion: Int,
    ) {
        Timber.tag("DatabaseBackup").i("Database upgrade $oldVersion -> $newVersion, backing up first")
        backupDatabase(context, dbName)
        delegate.onUpgrade(db, oldVersion, newVersion)
    }

    override fun onDowngrade(
        db: SupportSQLiteDatabase,
        oldVersion: Int,
        newVersion: Int,
    ) {
        Timber.tag("DatabaseBackup").i("Database downgrade $oldVersion -> $newVersion, backing up first")
        backupDatabase(context, dbName)
        delegate.onDowngrade(db, oldVersion, newVersion)
    }

    override fun onOpen(db: SupportSQLiteDatabase) {
        applyPragmaSettings(db)
        delegate.onOpen(db)
    }
}
