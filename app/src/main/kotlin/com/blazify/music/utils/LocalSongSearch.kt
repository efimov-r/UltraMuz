/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.utils

import com.blazify.innertube.YouTube
import com.blazify.innertube.models.SongItem
import kotlinx.coroutines.CancellationException
import kotlin.math.abs

/**
 * Finds the song a file on the phone holds in YouTube Music, for what the file does not say
 * itself: its cover, its artist, its album.
 *
 * The first result that ran about as long used to do, and a search always has one: a voice memo
 * got the cover of a Perry Como record. So the names have to agree as well, and nothing is
 * better than a guess: what is found here is shown as the song's own, and can be saved into it.
 */
object LocalSongSearch {
    /** How far lengths may differ between two copies of one recording. */
    private const val TOLERANCE_SECONDS = 8

    /** An album cut and a single edit, when the title and the artist are both the same. */
    private const val OTHER_CUT_TOLERANCE_SECONDS = 30

    /** With no artist to compare, the length has to say more. */
    private const val TITLE_ONLY_TOLERANCE_SECONDS = 5

    /** The song, or null when there is none. A failure means the search itself did not answer. */
    suspend fun find(
        title: String,
        artist: String?,
        seconds: Int,
    ): Result<SongItem?> {
        val query = query(title, artist)
        if (query.isBlank()) return Result.success(null)
        return YouTube
            .search(query, YouTube.SearchFilter.FILTER_SONG)
            .onFailure { if (it is CancellationException) throw it }
            .map { pick(it.items.filterIsInstance<SongItem>(), title, artist, seconds) }
    }

    /** What to search for: the artist once, though a file named "Artist - Title" says it twice. */
    internal fun query(
        title: String,
        artist: String?,
    ): String =
        if (artist == null) {
            plain(title)
        } else {
            "${SpotifyImport.searchTitle(titleAlone(title, artist))} ${plain(artist)}".trim()
        }

    internal fun pick(
        results: List<SongItem>,
        title: String,
        artist: String?,
        seconds: Int,
    ): SongItem? {
        val marks = versionMarks(title, artist.orEmpty())
        val offered =
            results.filter { it.duration != null && versionMarks(it.title, it.artists.joinToString(" ") { a -> a.name }) == marks }

        val names = names(title, artist)
        if (names.isEmpty()) {
            // Twenty songs are called "Home", and one of them is as long as any file. Only the best
            // known of a name is worth taking, the one the search puts first, and only at its length.
            val want = key(plain(title)).ifEmpty { return null }
            return offered
                .firstOrNull { key(it.title) == want }
                ?.takeIf { it.gap(seconds) <= TITLE_ONLY_TOLERANCE_SECONDS }
        }

        return offered
            .mapNotNull { item ->
                val by = item.artists.map { key(it.name) }
                val fits = names.filter { (wantTitle, wantArtists) -> titleFits(wantTitle, key(item.title)) && artistFits(wantArtists, by) }
                if (fits.isEmpty()) null else item to fits.any { (_, wantArtists) -> by.any { it in wantArtists } }
            }.filter { (item, _) ->
                // Two remixes of a song share its name, and only the length tells them apart.
                item.gap(seconds) <= if (marks.isEmpty()) OTHER_CUT_TOLERANCE_SECONDS else TOLERANCE_SECONDS
            }.minWithOrNull(
                compareBy<Pair<SongItem, Boolean>>(
                    { (item, _) -> item.gap(seconds) > TOLERANCE_SECONDS },
                    { (_, sameArtist) -> !sameArtist },
                    { (item, _) -> item.gap(seconds) },
                ),
            )?.first
    }

    /** Whether a song is still the one it was, so that what was found for it still holds. */
    internal fun isSameSong(
        title: String,
        artist: String?,
        otherTitle: String,
        otherArtist: String?,
    ): Boolean =
        key(titleAlone(title, artist)) == key(titleAlone(otherTitle, otherArtist)) &&
            key(plain(artist.orEmpty())) == key(plain(otherArtist.orEmpty())) &&
            versionMarks(title, "") == versionMarks(otherTitle, "")

    private fun SongItem.gap(seconds: Int) = abs((duration ?: 0) - seconds)

    /**
     * Every way to read who the song is by: the title, and the names its artist may go by. A file
     * without tags is only known by its name, and "Believer - Imagine Dragons" is as common there
     * as the other way round. Which half is the artist shows when both agree with a result.
     */
    private fun names(
        title: String,
        artist: String?,
    ): List<Pair<String, Set<String>>> {
        val ways = mutableListOf<Pair<String, String>>()
        if (artist != null) ways += titleAlone(title, artist) to artist
        val whole = plain(title)
        val dash = whole.indexOf(" - ")
        if (dash > 0) {
            val left = whole.take(dash)
            val right = whole.substring(dash + 3)
            ways += right to left
            ways += left to right
        }
        return ways
            .map { (name, by) -> key(name) to (SpotifyImport.splitArtists(plain(by)).map(::latin) + key(plain(by))).filter { it.isNotEmpty() }.toSet() }
            .filter { (name, by) -> name.isNotEmpty() && by.isNotEmpty() }
    }

    private fun titleFits(
        want: String,
        have: String,
    ): Boolean {
        if (want == have) return true
        val (short, long) = if (want.length <= have.length) want to have else have to want
        return short.isNotEmpty() && long.startsWith("$short ") && long.removePrefix("$short ").split(" ").all { it in SpotifyImport.VERSION_TAIL }
    }

    /** "Bob Marley" is also "Bob Marley & The Wailers", by whole words only. */
    private fun artistFits(
        want: Set<String>,
        have: List<String>,
    ) = want.any { w -> have.any { h -> h.isNotEmpty() && (" $w " in " $h " || " $h " in " $w ") } }

    /** The title of a file named "Artist - Title", which is shown whole. */
    private fun titleAlone(
        title: String,
        artist: String?,
    ): String {
        val whole = plain(title)
        val by = artist?.let(::plain) ?: return whole
        return if (whole.startsWith("$by - ", ignoreCase = true)) whole.substring(by.length + 3) else whole
    }

    /** Without the track number files often start with, and with one kind of dash. */
    private fun plain(text: String) =
        text
            .replace(Regex("[\u2013\u2014]"), "-")
            .replace(Regex("^\\s*\\d{1,3}\\s*[-.)]\\s+"), "")
            .trim()

    private fun key(text: String) = latin(SpotifyImport.normalize(text))

    /** Live, a remix, somebody's cover: not the song itself, though it has the same name. */
    private val VERSION_MARK =
        Regex(
            """\b(live|re-?recorded|remix|karaoke|instrumental|cover|tribute|sped up|slowed|nightcore|acoustic|demo)\b""",
            RegexOption.IGNORE_CASE,
        )

    private fun versionMarks(
        title: String,
        artists: String,
    ): Set<String> = VERSION_MARK.findAll("$title $artists").map { it.value.lowercase().replace("-", "") }.toSet()

    private val CYRILLIC =
        mapOf(
            'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'ґ' to "g", 'д' to "d", 'е' to "e", 'є' to "e", 'ж' to "zh",
            'з' to "z", 'и' to "i", 'і' to "i", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p",
            'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u", 'ф' to "f", 'х' to "h", 'ц' to "c", 'ч' to "ch", 'ш' to "sh",
            'щ' to "sh", 'ъ' to "", 'ы' to "i", 'ь' to "", 'э' to "e", 'ю' to "iu", 'я' to "ia",
        )

    /** The many ways to spell one Russian sound in Latin letters, brought to one. In this order. */
    private val SPELLINGS =
        listOf("shch" to "sh", "sch" to "sh", "kh" to "h", "ts" to "c", "j" to "y", "ye" to "e", "yo" to "e", "y" to "i", "ii" to "i")

    /**
     * "Gruppa krovi" by Kino is "Группа крови" by Кино: YouTube Music gives Russian names in
     * Russian, while old files have them in Latin letters. Not to be read, only to compare: both
     * sides go through it, names that never were Russian too.
     */
    private fun latin(normalized: String): String {
        val letters = normalized.map { CYRILLIC[it] ?: it.toString() }.joinToString("")
        return SPELLINGS.fold(letters) { text, (from, to) -> text.replace(from, to) }
    }
}
