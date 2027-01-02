/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.db.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import java.time.LocalDateTime

/**
 * A downloaded song and its file in Music. A row with no file is a song whose file is still to be
 * made, or one downloaded before the library came to this phone from a backup. Downloads shows
 * neither.
 *
 * Kept apart from [SongEntity], whose rows are often written back whole from a copy read earlier. A
 * download that finished in between lost its mark that way.
 */
@Entity(
    tableName = "downloaded_file",
    foreignKeys = [
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["id"],
            childColumns = ["songId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class DownloadedFile(
    @PrimaryKey val songId: String,
    // The file's number in MediaStore, null while the song has no file of its own in Music. Not
    // unique: YouTube can have one recording under several IDs, and they share the file.
    @ColumnInfo(index = true) val mediaId: Long? = null,
    val savedAt: LocalDateTime,
)
