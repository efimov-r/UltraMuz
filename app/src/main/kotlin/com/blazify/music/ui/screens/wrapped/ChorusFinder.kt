/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.wrapped

import android.content.Context
import com.blazify.music.db.entities.LyricsEntity
import com.blazify.music.db.entities.Song
import com.blazify.music.lyrics.LyricsEntry
import com.blazify.music.lyrics.LyricsUtils
import com.blazify.music.models.toMediaMetadata
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Finds where a song's chorus starts, so Wrapped's soundtrack plays the part people know. */
internal class ChorusFinder(
    context: Context,
) {
    private val ep = EntryPointAccessors.fromApplication(context.applicationContext, WrappedEntryPoint::class.java)

    /**
     * Where a song's chorus starts, in ms: the line sung most often, from its synced lyrics, or 40 %
     * of the way in when it has none. Wrapped's soundtrack starts each song here.
     */
    suspend fun chorusMs(id: String): Long =
        withContext(Dispatchers.IO) {
            val song = runCatching { ep.databaseDao().getSongById(id) }.getOrNull()
            val durationMs = ((song?.song?.duration ?: -1).coerceAtLeast(0) * 1000L)
            val entries = lyrics(id, song)
            val chorus = entries?.let { pickChorus(it, durationMs) }
            chorus?.let { entries[it].time } ?: (if (durationMs > 0) (durationMs * .4).toLong() else 45_000L)
        }

    /** Synced lyrics: the ones already saved for the song, else a fresh look-up (8 s at most). */
    private suspend fun lyrics(
        id: String,
        song: Song?,
    ): List<LyricsEntry>? {
        var text = runCatching { ep.databaseDao().lyrics(id).first()?.lyrics }.getOrNull()
        if ((text.isNullOrBlank() || text == LyricsEntity.LYRICS_NOT_FOUND) && song != null) {
            text = withTimeoutOrNull(8_000) { runCatching { ep.lyricsHelper().getLyrics(song.toMediaMetadata()).lyrics }.getOrNull() }
        }
        if (text.isNullOrBlank() || text == LyricsEntity.LYRICS_NOT_FOUND) return null
        val entries = runCatching { LyricsUtils.parseLyrics(text) }.getOrNull() ?: return null
        // Plain lyrics parse to lines without times, which say nothing about where the chorus is.
        return entries.takeIf { list -> list.count { it.time > 0 } >= 4 }
    }

    private fun usable(e: LyricsEntry) = e.text.any { it.isLetterOrDigit() }

    private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() || it == ' ' }.replace(Regex("\\s+"), " ").trim()

    /**
     * The chorus: the line sung most often in the body of the song (20–85 % in), first heard
     * there. Without a repeated line, the line closest to 35 % of the way in.
     */
    private fun pickChorus(
        entries: List<LyricsEntry>,
        durationMs: Long,
    ): Int? {
        val idx = entries.indices.filter { usable(entries[it]) }
        if (idx.size < 4) return null
        val dur = if (durationMs > 0) durationMs else entries[idx.last()].time + 10_000
        val lo = (dur * .2).toLong()
        val hi = (dur * .85).toLong()
        val groups = idx.groupBy { norm(entries[it].text) }.filter { it.key.length >= 6 && it.value.size >= 2 }
        val best =
            groups.values
                .mapNotNull { g -> g.firstOrNull { entries[it].time in lo..hi }?.let { first -> first to g.size } }
                .maxWithOrNull(compareBy<Pair<Int, Int>> { it.second }.thenBy { -entries[it.first].time })
        if (best != null) return best.first
        return idx.filter { entries[it].time in lo..hi }.minByOrNull { kotlin.math.abs(entries[it].time - dur * .35) }
    }
}
