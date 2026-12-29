/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import com.blazify.music.LocalDatabase
import com.blazify.music.LocalPlayerConnection
import com.blazify.music.R
import com.blazify.music.constants.AiProviderKey
import com.blazify.music.constants.DeeplApiKey
import com.blazify.music.constants.OpenRouterApiKey
import com.blazify.music.constants.TranslateModeKey
import com.blazify.music.db.entities.LyricsEntity
import com.blazify.music.lyrics.LyricsTranslationHelper
import com.blazify.music.lyrics.layOutTranslation
import com.blazify.music.lyrics.words
import com.blazify.music.models.MediaMetadata
import com.blazify.music.playback.PlayerConnection
import com.blazify.music.ui.component.BlazeLoader
import com.blazify.music.ui.component.LyricsSourceDialog
import com.blazify.music.utils.rememberPreference
import com.blazify.music.viewmodels.LyricsMenuViewModel
import kotlinx.coroutines.launch

/**
 * A song's whole lyrics as text to read, select and copy. The window stays on [song], the one it
 * was opened for, when the player moves on, so nobody loses their place or their selection.
 */
@Composable
fun LyricsDialog(
    song: MediaMetadata,
    onOpenTranslationSettings: () -> Unit,
    onDismiss: () -> Unit,
    viewModel: LyricsMenuViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val coroutineScope = rememberCoroutineScope()
    // The app's own language, whether it was chosen in the settings or is the phone's.
    val language = LocalConfiguration.current.locales[0]

    val entity by remember(song.id) { database.lyrics(song.id) }.collectAsStateWithLifecycle(initialValue = null)
    val original = remember(entity?.lyrics) { entity?.words() }
    // Lyrics saved long ago may not say where they came from.
    val source = entity?.provider?.takeIf { original != null && it.isNotBlank() && it != "Unknown" }

    val provider by rememberPreference(AiProviderKey, LyricsTranslationHelper.DEFAULT_PROVIDER)
    val apiKey by rememberPreference(OpenRouterApiKey, "")
    val deeplApiKey by rememberPreference(DeeplApiKey, "")
    val translateMode by rememberPreference(TranslateModeKey, LyricsTranslationHelper.DEFAULT_MODE)
    val hasApiKey = (if (provider == "DeepL") deeplApiKey else apiKey).isNotBlank()

    val translation =
        remember(entity, original, language, translateMode) {
            entity
                ?.takeIf {
                    it.translatedLyrics.isNotBlank() &&
                        it.translationLanguage == language.toLanguageTag() &&
                        it.translationMode == translateMode
                }?.let { saved -> original?.let { layOutTranslation(it, saved.translatedLyrics) } }
        }
    var showTranslation by rememberSaveable { mutableStateOf(false) }
    var translating by remember { mutableStateOf(false) }
    var translationError by remember { mutableStateOf<String?>(null) }
    val translationFailed = stringResource(R.string.ai_error_translation_failed)

    val shownTranslation = translation.takeIf { showTranslation }
    val text = shownTranslation ?: original

    var showSources by rememberSaveable { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnClickOutside = false,
                // Edge to edge, so the player does not show under the navigation bar.
                decorFitsSystemWindows = false,
            ),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize().systemBarsPadding()) {
                Column(modifier = Modifier.widthIn(max = 600.dp).fillMaxSize().padding(horizontal = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                        IconButton(onClick = onDismiss) {
                            Icon(painterResource(R.drawable.close), contentDescription = stringResource(R.string.close))
                        }
                        Column(modifier = Modifier.weight(1f).padding(horizontal = 8.dp)) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = song.artists.joinToString { it.name },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            enabled = original != null && !translating,
                            onClick = {
                                translationError = null
                                val lyrics = entity
                                when {
                                    shownTranslation != null -> showTranslation = false
                                    translation != null -> showTranslation = true
                                    !hasApiKey -> onOpenTranslationSettings()
                                    lyrics != null ->
                                        coroutineScope.launch {
                                            translating = true
                                            viewModel
                                                .translate(lyrics, language)
                                                .onSuccess { showTranslation = true }
                                                .onFailure { translationError = it.message ?: translationFailed }
                                            translating = false
                                        }
                                }
                            },
                        ) {
                            if (translating) {
                                BlazeLoader(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    painterResource(R.drawable.translate),
                                    contentDescription = stringResource(R.string.ai_lyrics_translation),
                                    tint = if (shownTranslation != null) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                                )
                            }
                        }
                        IconButton(
                            enabled = text != null,
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Lyrics", text))
                                Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
                            },
                        ) {
                            Icon(painterResource(R.drawable.content_copy), contentDescription = stringResource(R.string.copy))
                        }
                    }

                    LyricsSourceButton(source = source, onClick = { showSources = true })

                    translationError?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }

                    // The window opens only for a song that has lyrics, so there is no text only for the
                    // moment they are being read from the database.
                    if (text != null) {
                        // One text and not a list of lines: a selection goes on past the edge of the
                        // screen, where a list would have let the lines it began on go.
                        SelectionContainer(modifier = Modifier.weight(1f)) {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState())
                                        .padding(horizontal = 8.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
            }
        }

        if (showSources) {
            LyricsSourceDialog(
                mediaMetadata = song.copy(duration = songSeconds(song, playerConnection)),
                currentSource = source,
                viewModel = viewModel,
                onPick = { picked ->
                    showSources = false
                    showTranslation = false
                    translationError = null
                    database.query {
                        upsert(LyricsEntity(id = song.id, lyrics = picked.lyrics, provider = picked.providerName))
                    }
                },
                onDismiss = { showSources = false },
            )
        }
    }
}

/** Names the [source] of the lyrics on show, when it is known, and opens the list of the others. */
@Composable
private fun LyricsSourceButton(
    source: String?,
    onClick: () -> Unit,
) {
    FilledTonalButton(
        onClick = onClick,
        contentPadding = PaddingValues(start = 14.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        colors =
            ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
    ) {
        Icon(painterResource(R.drawable.lyrics), null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(source ?: stringResource(R.string.lyrics_sources))
        Spacer(Modifier.width(2.dp))
        Icon(painterResource(R.drawable.expand_more), null, Modifier.size(18.dp))
    }
}

/** How long [song] is in seconds, from the player when the song came without a length; -1 if neither knows. */
private fun songSeconds(
    song: MediaMetadata,
    playerConnection: PlayerConnection,
): Int {
    if (song.duration > 0) return song.duration
    val player = playerConnection.player
    val playing = player.duration.takeIf { player.currentMediaItem?.mediaId == song.id && it != C.TIME_UNSET && it > 0 }
    return playing?.let { (it / 1000).toInt() } ?: -1
}
