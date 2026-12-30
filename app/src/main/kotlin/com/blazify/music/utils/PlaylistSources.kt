/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.utils

import androidx.annotation.DrawableRes
import com.blazify.innertube.YouTube
import com.blazify.innertube.models.SongItem
import com.blazify.music.R
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * The apps a playlist can be brought over from, each read from the page or open API behind
 * its share link: no key, no sign-in, nothing but the song names (the sound always comes
 * from YouTube Music). Tidal, Amazon Music and the like hand a page without the list to
 * anyone not signed in, so those cannot be brought over.
 */
enum class ImportSource(
    /** The app's own name: never translated. */
    val label: String,
    @DrawableRes val logo: Int,
) {
    SPOTIFY("Spotify", R.drawable.import_logo_spotify),
    APPLE_MUSIC("Apple Music", R.drawable.import_logo_applemusic),
    YOUTUBE_MUSIC("YouTube Music", R.drawable.import_logo_ytmusic),
    DEEZER("Deezer", R.drawable.import_logo_deezer),
    ;

    /** Whether [link] looks like one of this app's playlists or albums. */
    fun accepts(link: String): Boolean = PlaylistSources.parse(this, link.trim()) != null

    companion object {
        /** The app a pasted link belongs to, whichever was picked. */
        fun of(link: String): ImportSource? = entries.firstOrNull { it.accepts(link) }
    }
}

object PlaylistSources {
    /** A list read from another app: names to search for, or YouTube songs that need no search. */
    data class Read(
        val name: String,
        val tracks: List<SpotifyPlaylist.Track>,
        val mayHaveMore: Boolean,
        val ready: List<SongItem> = emptyList(),
    )

    private const val BROWSER =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"

    private val json = Json { ignoreUnknownKeys = true }

    private val client by lazy { HttpClient(CIO) }

    private val SPOTIFY_SHORT = Regex("""https?://(spotify\.link|spoti\.fi)/\S+""")
    private val APPLE = Regex("""music\.apple\.com/([a-z]{2})/(playlist|album)/[^/?#]+/((?:pl\.)?[A-Za-z0-9.\-]+)""")
    private val YT = Regex("""(?:youtube\.com|youtu\.be)\S*[?&]list=([A-Za-z0-9_\-]+)""")
    private val DEEZER = Regex("""deezer\.com/(?:[a-z]{2}/)?(playlist|album)/(\d+)""")
    private val DEEZER_SHORT = Regex("""https?://(link\.deezer\.com|deezer\.page\.link|dzr\.page\.link)/\S+""")

    /** The parts of [link] that matter to [source] (a kind and an id), or null when it is not theirs. */
    fun parse(source: ImportSource, link: String): Pair<String, String>? =
        when (source) {
            ImportSource.SPOTIFY ->
                SpotifyPlaylist.parseLink(link) ?: SPOTIFY_SHORT.find(link)?.let { "short" to it.value }
            ImportSource.APPLE_MUSIC -> APPLE.find(link)?.let { it.groupValues[2] to it.value }
            ImportSource.YOUTUBE_MUSIC -> YT.find(link)?.let { "playlist" to it.groupValues[1] }
            ImportSource.DEEZER ->
                DEEZER.find(link)?.let { it.groupValues[1] to it.groupValues[2] }
                    ?: DEEZER_SHORT.find(link)?.let { "short" to it.value }
        }

    suspend fun read(source: ImportSource, link: String): Result<Read> =
        runCatching {
            val (kind, id) = parse(source, link.trim()) ?: throw IllegalArgumentException("not a ${source.label} link")
            when (source) {
                ImportSource.SPOTIFY -> {
                    val full = if (kind == "short") finalUrl(id) else link.trim()
                    val list = SpotifyPlaylist.read(full).getOrThrow()
                    Read(list.name, list.tracks, list.mayHaveMore)
                }
                ImportSource.APPLE_MUSIC -> apple(id)
                ImportSource.YOUTUBE_MUSIC -> youtube(id)
                ImportSource.DEEZER -> {
                    if (kind == "short") {
                        val (k, i) = DEEZER.find(finalUrl(id))?.let { it.groupValues[1] to it.groupValues[2] }
                            ?: throw IllegalArgumentException("short link went nowhere")
                        deezer(k, i)
                    } else {
                        deezer(kind, id)
                    }
                }
            }.also { if (it.tracks.isEmpty() && it.ready.isEmpty()) throw IllegalStateException("no songs in the list") }
        }

    private suspend fun page(url: String): String =
        client
            .get(url) {
                header("User-Agent", BROWSER)
                header("Accept-Language", "en")
            }.bodyAsText()

    /** Where a short share link really goes (the client follows the redirects). */
    private suspend fun finalUrl(url: String): String {
        val response: HttpResponse =
            client.get(url) {
                header("User-Agent", BROWSER)
            }
        return response.call.request.url
            .toString()
    }

    /**
     * Apple Music: the page carries the list it draws as JSON. Every song row has a title, an
     * artist name and a length; the playlist's own name is the page's MusicPlaylist entry.
     */
    internal fun apple(page: String, fallbackName: String): Read {
        val data =
            Regex("""id="serialized-server-data">(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
                .find(page)
                ?.groupValues
                ?.get(1)
                ?: throw IllegalStateException("no track list on the page")
        val tracks = mutableListOf<SpotifyPlaylist.Track>()
        fun walk(e: JsonElement) {
            when (e) {
                is JsonObject -> {
                    val title = e["title"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }
                    val artist = e["artistName"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }
                    val duration = e["duration"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.longOrNull }
                    if (title != null && artist != null && duration != null) {
                        tracks += SpotifyPlaylist.Track(title.trim(), artist.trim(), (duration / 1000).toInt())
                    } else {
                        e.values.forEach(::walk)
                    }
                }
                is JsonArray -> e.forEach(::walk)
                else -> Unit
            }
        }
        walk(json.parseToJsonElement(data))
        val name =
            Regex(""""@type":"Music(?:Playlist|Album)","name":"((?:[^"\\]|\\.)*)"""")
                .find(page)
                ?.groupValues
                ?.get(1)
                ?.let { runCatching { json.decodeFromString<String>("\"$it\"") }.getOrNull() }
                ?: fallbackName
        // The page lists the first hundred; a longer list is cut there.
        return Read(name, tracks.distinct(), mayHaveMore = tracks.size >= 100)
    }

    private suspend fun apple(url: String): Read = apple(page("https://$url"), "Apple Music playlist")

    /** YouTube Music: the songs are already here, so they are added as they are, with no search. */
    private suspend fun youtube(id: String): Read {
        val first = YouTube.playlist(if (id.startsWith("VL")) id.drop(2) else id).getOrThrow()
        val songs = first.songs.toMutableList()
        var next = first.songsContinuation
        var rounds = 0
        while (next != null && rounds++ < 50) {
            val more = YouTube.playlistContinuation(next).getOrNull() ?: break
            songs += more.songs
            next = more.continuation
        }
        return Read(first.playlist.title, emptyList(), mayHaveMore = false, ready = songs.distinctBy { it.id })
    }

    /** Deezer: an open API, a hundred songs a page. */
    private suspend fun deezer(
        kind: String,
        id: String,
    ): Read {
        val head = json.parseToJsonElement(page("https://api.deezer.com/$kind/$id")).jsonObject
        if (head["error"] != null) throw IllegalStateException("Deezer: ${head["error"]}")
        val name = head["title"]?.jsonPrimitive?.contentOrNull ?: "Deezer playlist"
        val albumArtist = (head["artist"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull
        val tracks = mutableListOf<SpotifyPlaylist.Track>()
        var url: String? = "https://api.deezer.com/$kind/$id/tracks?limit=100"
        var rounds = 0
        while (url != null && rounds++ < 100) {
            val body = json.parseToJsonElement(page(url)).jsonObject
            (body["data"] as? JsonArray).orEmpty().forEach { item ->
                val o = item.jsonObject
                val title = o["title"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val artist = (o["artist"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull ?: albumArtist.orEmpty()
                val seconds = o["duration"]?.jsonPrimitive?.intOrNull ?: 0
                tracks += SpotifyPlaylist.Track(title, artist, seconds)
            }
            url = body["next"]?.jsonPrimitive?.contentOrNull
        }
        return Read(name, tracks, mayHaveMore = false)
    }
}
