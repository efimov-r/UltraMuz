/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blazify.music.constants.TranslateModeKey
import com.blazify.music.db.MusicDatabase
import com.blazify.music.db.entities.LyricsEntity
import com.blazify.music.lyrics.LyricsHelper
import com.blazify.music.lyrics.LyricsResult
import com.blazify.music.lyrics.LyricsTranslationHelper
import com.blazify.music.lyrics.plainLyrics
import com.blazify.music.utils.dataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

/** What the lyrics window does behind its buttons: asking every source and translating a song's lyrics. */
@HiltViewModel
class LyricsMenuViewModel
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val lyricsHelper: LyricsHelper,
    val database: MusicDatabase,
) : ViewModel() {
    private var job: Job? = null
    val results = MutableStateFlow(emptyList<LyricsResult>())
    val isLoading = MutableStateFlow(false)

    fun search(
        mediaId: String,
        title: String,
        artist: String,
        duration: Int,
        album: String? = null,
    ) {
        isLoading.value = true
        results.value = emptyList()
        job?.cancel()
        job =
            viewModelScope.launch(Dispatchers.IO) {
                lyricsHelper.getAllLyrics(mediaId, title, artist, duration, album) { result ->
                    results.update {
                        it + result
                    }
                }
                isLoading.value = false
            }
    }

    fun cancelSearch() {
        job?.cancel()
        job = null
    }

    /**
     * Translates the lyrics in [entity] into [language] and saves the translation beside them.
     * Closing the window does not stop it: the listener's own key has paid for it by then.
     */
    suspend fun translate(
        entity: LyricsEntity,
        language: Locale,
    ): Result<Unit> =
        viewModelScope
            .async(Dispatchers.IO) {
                val mode = context.dataStore.data.first()[TranslateModeKey] ?: LyricsTranslationHelper.DEFAULT_MODE
                val lines = plainLyrics(entity.lyrics).lines().filter { it.isNotBlank() }
                LyricsTranslationHelper.translate(context, lines, language).map { translated ->
                    // Another source may have been chosen in the meantime; these are not its words.
                    val current = database.lyrics(entity.id).first()
                    if (current?.lyrics == entity.lyrics) {
                        database.query {
                            upsert(
                                current.copy(
                                    translatedLyrics = translated.joinToString("\n") { it.replace('\n', ' ') },
                                    translationLanguage = language.toLanguageTag(),
                                    translationMode = mode,
                                ),
                            )
                        }
                    }
                }
            }.await()
}
