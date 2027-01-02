/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import com.blazify.innertube.YouTube
import com.blazify.innertube.models.SongItem
import com.blazify.innertube.pages.AlbumPage
import com.blazify.music.db.MusicDatabase
import com.blazify.music.db.entities.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import timber.log.Timber

/** What the file of a song needs to know about its album. */
internal data class AlbumFacts(
    val artists: List<String>,
    val year: Int?,
    val songCount: Int?,
    /** Which song of the album this is, from 1. Null when the album does not list it. */
    val number: Int?,
)

/**
 * Finds the album of a song that is about to become a file.
 *
 * An album opened in the app is in the library with all of its songs, and that is where most
 * downloads come from. YouTube is asked only about the rest, such as songs of a playlist or of the
 * search. What it answers is not written to the library, where nobody asked for that album.
 */
internal class AlbumLookup(
    private val database: MusicDatabase,
    private val fetchSong: suspend (songId: String) -> Result<SongItem?> = { id -> YouTube.queue(listOf(id)).map { it.firstOrNull() } },
    private val fetch: suspend (albumId: String) -> Result<AlbumPage> = { YouTube.album(it) },
) {
    /** The last answer: the songs of one album mostly come one after another. */
    @Volatile
    private var last: Pair<String, AlbumPage>? = null

    /**
     * [song] together with the album it is from. A song found by the search can come without one, and
     * YouTube names it when asked about that song alone. A music video is not from any album.
     */
    suspend fun withAlbum(song: Song): Song =
        withContext(Dispatchers.IO) {
            if (song.song.albumId != null || song.song.isVideo) return@withContext song
            val album =
                fetchSong(song.id)
                    .onFailure { Timber.tag("AlbumLookup").w(it, "No answer about the album of ${song.id}") }
                    .getOrNull()
                    ?.album ?: return@withContext song
            song.copy(song = song.song.copy(albumId = album.id, albumName = album.name))
        }

    /** Null when the song has no album, or nothing could be found out about it. */
    suspend fun find(song: Song): AlbumFacts? =
        withContext(Dispatchers.IO) {
            val albumId = song.song.albumId ?: return@withContext null
            val saved = saved(albumId, song.id)
            if (saved?.number != null) return@withContext saved
            page(albumId)?.factsFor(song) ?: saved
        }

    private suspend fun saved(
        albumId: String,
        songId: String,
    ): AlbumFacts? {
        val album = database.album(albumId).first() ?: return null
        val order = database.albumArtistMaps(albumId).associate { it.artistId to it.order }
        return AlbumFacts(
            artists = album.artists.sortedBy { order[it.id] }.map { it.name },
            year = album.album.year,
            songCount = album.album.songCount.takeIf { it > 0 },
            number = database.indexInAlbum(songId, albumId)?.plus(1),
        )
    }

    private suspend fun page(albumId: String): AlbumPage? {
        last?.let { (id, page) -> if (id == albumId) return page }
        return fetch(albumId)
            .onSuccess { last = albumId to it }
            .onFailure { Timber.tag("AlbumLookup").w(it, "No answer about the album $albumId") }
            .getOrNull()
    }
}

/**
 * A song found elsewhere can have another ID than the same song in the album's own list. Its exact
 * title tells it then, as long as no other song there is called the same.
 */
internal fun AlbumPage.factsFor(song: Song): AlbumFacts {
    val index =
        songs.indexOfFirst { it.id == song.id }.takeIf { it >= 0 }
            ?: songs.indices.singleOrNull { songs[it].title.equals(song.title, ignoreCase = true) }
    return AlbumFacts(
        artists = album.artists.orEmpty().map { it.name },
        year = album.year,
        songCount = songs.size.takeIf { it > 0 },
        number = index?.plus(1),
    )
}
