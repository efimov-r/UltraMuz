/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blazify.music.R
import com.blazify.music.lyrics.LyricsResult
import com.blazify.music.lyrics.lyricsBySource
import com.blazify.music.models.MediaMetadata
import com.blazify.music.viewmodels.LyricsMenuViewModel

/**
 * The sources that have the song's lyrics, with [currentSource], the one on show, marked. Picking
 * another hands over what it has.
 */
@Composable
internal fun LyricsSourceDialog(
    mediaMetadata: MediaMetadata,
    currentSource: String?,
    viewModel: LyricsMenuViewModel,
    onPick: (LyricsResult) -> Unit,
    onDismiss: () -> Unit,
) {
    val results by viewModel.results.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()

    val found = remember(results) { lyricsBySource(results) }
    // The one on show is there from the start and the others join below it as they answer, so no
    // row moves away from under a finger.
    val sources = listOfNotNull(currentSource) + found.keys.filter { it != currentSource }

    LaunchedEffect(mediaMetadata.id) {
        viewModel.search(
            mediaMetadata.id,
            mediaMetadata.title,
            mediaMetadata.artists.joinToString { it.name },
            mediaMetadata.duration,
            mediaMetadata.album?.title,
        )
    }

    val close = {
        viewModel.cancelSearch()
        onDismiss()
    }

    ListDialog(onDismiss = close) {
        items(sources, key = { it }) { source ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            val picked = found[source].takeIf { source != currentSource }
                            if (picked == null) {
                                close()
                            } else {
                                viewModel.cancelSearch()
                                onPick(picked)
                            }
                        }.padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                RadioButton(selected = source == currentSource, onClick = null)
                Text(text = source, modifier = Modifier.padding(start = 16.dp))
            }
        }

        if (isLoading) {
            item {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    BlazeLoader()
                }
            }
        } else if (sources.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.lyrics_not_found),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                )
            }
        }
    }
}
