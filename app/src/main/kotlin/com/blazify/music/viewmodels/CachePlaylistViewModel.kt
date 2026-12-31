/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blazify.music.constants.HideExplicitKey
import com.blazify.music.constants.HideVideoSongsKey
import com.blazify.music.db.MusicDatabase
import com.blazify.music.db.entities.Song
import com.blazify.music.extensions.filterExplicit
import com.blazify.music.extensions.filterVideoSongs
import com.blazify.music.playback.SongCache
import com.blazify.music.utils.dataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class CachePlaylistViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val database: MusicDatabase,
        private val songCache: SongCache,
    ) : ViewModel() {
        /**
         * A look at the cache every few seconds, so a song played to its end joins the list, and one
         * removed from the cache leaves it, soon after. Only the cache's own in-memory index is read
         * on each look, never the database.
         */
        private val playedIds =
            flow {
                while (true) {
                    emit(songCache.played())
                    delay(CACHE_CHECK_MS)
                }
            }.distinctUntilChanged()

        // The list is the songs played to their end that are still whole in the song cache, the
        // latest first; downloads have a list of their own. It used to be rebuilt every second by
        // loading every song in both caches with all its details: with thousands of downloads that
        // was tens of megabytes a second, it kept the database busy for the downloads, and it ran
        // the app out of memory. Now the database is read only when songs change, the work runs
        // only while the list is on screen, and off the main thread.
        @OptIn(ExperimentalCoroutinesApi::class)
        val cachedSongs: StateFlow<List<Song>> =
            combine(
                playedIds.flatMapLatest { database.songsInOrder(it) },
                context.dataStore.data
                    .map { (it[HideExplicitKey] ?: false) to (it[HideVideoSongsKey] ?: false) }
                    .distinctUntilChanged(),
            ) { songs, (hideExplicit, hideVideoSongs) ->
                songs
                    .filterExplicit(hideExplicit)
                    .filterVideoSongs(hideVideoSongs)
            }.distinctUntilChanged()
                .flowOn(Dispatchers.Default)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

        private companion object {
            const val CACHE_CHECK_MS = 2_000L
        }
    }
