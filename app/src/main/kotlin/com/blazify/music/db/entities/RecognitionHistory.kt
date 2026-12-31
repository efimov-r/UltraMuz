/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.db.entities

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDateTime

@Entity(tableName = "recognition_history")
data class RecognitionHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val artist: String,
    val coverArtUrl: String? = null,
    val youtubeVideoId: String? = null,
    val recognizedAt: LocalDateTime = LocalDateTime.now(),
)
