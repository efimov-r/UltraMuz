/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.lyrics

import com.blazify.music.db.entities.LyricsEntity

private val LRC_TIMESTAMP_HINT = Regex("""\[\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?\]""")

/**
 * Whether raw lyrics text is time-synced (LRC-style): it carries at least one `[mm:ss.xx]`
 * tag, wherever that first tag sits — after a BOM, blank lines or `[ar:]` / `[ti:]` tags.
 *
 * Starting with `[` is not enough. Plain lyrics often open with a section header such as
 * `[Verse 1]`, and treating those as synced left every line without a time.
 */
fun lyricsTextLooksSynced(lyrics: String?): Boolean {
    if (lyrics.isNullOrBlank()) return false
    return LRC_TIMESTAMP_HINT.containsMatchIn(lyrics.take(4096))
}

/**
 * The words of [lyrics] alone, as they are read and copied: synced lyrics lose their times, plain
 * ones come back as they are. A time with no words after it is the pause between two verses, and
 * stays as a blank line.
 */
fun plainLyrics(lyrics: String): String {
    val timed = if (lyricsTextLooksSynced(lyrics)) LyricsUtils.parseLyrics(lyrics) else emptyList()
    return if (timed.isEmpty()) lyrics.trim() else timed.joinToString("\n") { it.text.trim() }.trim()
}

/** The saved lyrics as plain text, or null when what is saved is that there are none. */
fun LyricsEntity.words(): String? =
    lyrics.takeIf { it != LyricsEntity.LYRICS_NOT_FOUND }?.let(::plainLyrics)?.takeIf { it.isNotEmpty() }

/**
 * What to show for each source in [results], in the order they answered. A source may send several
 * texts, the closest match first. One with times is kept over a plain one: the Ring player's lines
 * and the chorus in Wrapped go by them. A source that sent no words is left out.
 */
fun lyricsBySource(results: List<LyricsResult>): Map<String, LyricsResult> =
    results
        .filter { plainLyrics(it.lyrics).isNotEmpty() }
        .groupBy { it.providerName }
        .mapValues { (_, texts) -> texts.firstOrNull { lyricsTextLooksSynced(it.lyrics) } ?: texts.first() }

/**
 * [translated] set out like [lyrics]. A translation has one line for each line that has words, so
 * the blank lines between verses go back in here, and a line that came back empty keeps its original.
 */
fun layOutTranslation(
    lyrics: String,
    translated: String,
): String {
    val lines = translated.lines().iterator()
    return lyrics.lines().joinToString("\n") { line ->
        if (line.isBlank() || !lines.hasNext()) line else lines.next().ifBlank { line }
    }
}
