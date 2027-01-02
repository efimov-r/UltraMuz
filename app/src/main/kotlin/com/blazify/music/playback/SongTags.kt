/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import com.blazify.music.db.entities.Song

/**
 * What the file of a downloaded song says about it: where it goes, what it is called and which tags
 * are written into it.
 *
 * Besides the tags every player reads there are a few of our own. By them the song is known again
 * from its file alone, after the app was installed anew or its library was lost.
 */
internal data class SongTags(
    val id: String,
    val title: String,
    val artists: List<Artist>,
    val album: String?,
    val albumId: String?,
    val albumArtists: List<String>,
    val year: Int?,
    val number: Int?,
    val songCount: Int?,
    val loudness: Double?,
) {
    /** [id] is YouTube's, or null for an artist it has no page for. */
    data class Artist(
        val id: String?,
        val name: String,
    )

    /** A single is an album of one song, and a folder for each of them would only be in the way. */
    private val albumFolder = album?.takeIf { songCount != 1 }

    /**
     * The folder inside [root]. It is called after the first artist alone: with all of them in the
     * name, every album made together with somebody would stand apart from the artist's others.
     */
    fun folder(root: String): String =
        listOfNotNull(root, albumArtists.firstOrNull() ?: artists.firstOrNull()?.name, albumFolder)
            .mapIndexed { index, name -> if (index == 0) name else fileSafe(name) }
            .joinToString("/")

    /** Songs in an album's folder begin with their number, so that they stand in the album's order. */
    fun fileName(extension: String): String {
        val digits = maxOf(2, songCount?.toString()?.length ?: 0)
        val prefix = number?.takeIf { albumFolder != null }?.let { "$it".padStart(digits, '0') + " " }
        return fileSafe(prefix.orEmpty() + title) + ".$extension"
    }

    /** The tags by their names in TagLib, for a file with this [extension]. */
    fun fields(extension: String): Map<String, List<String>> =
        buildMap {
            put("TITLE", listOf(title))
            // All in one line: of a field written twice Android shows one artist only.
            if (artists.isNotEmpty()) put("ARTIST", listOf(artists.joinToString { it.name }))
            val albumArtist = albumArtists.joinToString().ifEmpty { artists.firstOrNull()?.name }
            albumArtist?.let { put("ALBUMARTIST", listOf(it)) }
            album?.let { put("ALBUM", listOf(it)) }
            number?.let { put("TRACKNUMBER", listOf("$it")) }
            year?.let {
                put("DATE", listOf("$it"))
                // In Opus Android takes the year from a field of its own.
                if (extension == "opus") put("YEAR", listOf("$it"))
            }

            put(ID_FIELD, listOf(id))
            albumId?.let { put(ALBUM_ID_FIELD, listOf(it)) }
            // One by one, unlike above: "Tyler, The Creator" cannot be told from two artists in a line.
            if (artists.isNotEmpty()) put(ARTIST_FIELD, artists.map { "${it.id.orEmpty()}|${it.name}" })
            loudness?.let { put(LOUDNESS_FIELD, listOf("$it")) }
        }

    companion object {
        // In capitals: under any other name an .m4a file does not take them.
        const val ID_FIELD = "YOUTUBE_ID"
        const val ALBUM_ID_FIELD = "YOUTUBE_ALBUM_ID"

        /** Each artist as "ID|name", with nothing in front of the line when there is no ID. */
        const val ARTIST_FIELD = "YOUTUBE_ARTIST"

        /** In LUFS. A song played from its file asks YouTube nothing, and levelling needs this. */
        const val LOUDNESS_FIELD = "YOUTUBE_LOUDNESS"

        /** [facts] are null when nothing is known about the album besides its name. */
        fun of(
            song: Song,
            facts: AlbumFacts?,
        ) = SongTags(
            id = song.id,
            title = song.title.trim().ifEmpty { song.id },
            artists =
                song.orderedArtists
                    .filter { it.name.isNotBlank() }
                    // The library makes up an ID for an artist who came without one.
                    .map { artist -> Artist(artist.id.takeIf { artist.isYouTubeArtist }, artist.name.trim()) },
            album = song.song.albumName?.trim()?.ifEmpty { null },
            albumId = song.song.albumId,
            albumArtists = facts?.artists.orEmpty().map { it.trim() }.filter { it.isNotEmpty() },
            year = facts?.year,
            number = facts?.number,
            songCount = facts?.songCount,
            loudness = song.format?.measuredLufs,
        )

        /**
         * Android puts "_" in place of the signs a name cannot hold, but two things it leaves to us.
         * It takes "AC/DC" for a folder inside a folder, and what begins with a dot is hidden from
         * every player, as all of "...Baby One More Time" would be.
         */
        private fun fileSafe(name: String): String {
            val whole = name.replace('/', '_')
            return if (whole.startsWith('.')) "_$whole" else whole
        }
    }
}
