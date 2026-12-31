/**
 * Blazify Project (C) 2026
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.menu

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import com.blazify.music.ui.component.BlazeDownloadLoader
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.offline.Download
import com.blazify.music.R
import com.blazify.music.db.entities.Playlist
import com.blazify.music.db.entities.PlaylistSong
import com.blazify.music.db.entities.Song
import com.blazify.music.models.MediaMetadata
import com.blazify.music.models.toMediaMetadata
import com.blazify.music.ui.component.DefaultDialog
import com.blazify.music.ui.component.Material3MenuGroup
import com.blazify.music.ui.component.Material3MenuItemData
import com.blazify.music.utils.ExportFormat
import com.blazify.music.utils.PlaylistExporter
import com.blazify.music.utils.getExportFileUri
import com.blazify.music.utils.saveToPublicDocuments
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File

/**
 * Menu for Local Playlist Screen
 */
@Composable
fun LocalPlaylistMenu(
    playlist: Playlist,
    songs: List<PlaylistSong>,
    context: Context,
    downloadState: Int,
    onEdit: () -> Unit,
    onSync: () -> Unit,
    onDelete: () -> Unit,
    onDownload: () -> Unit,
    onQueue: () -> Unit,
    onDismiss: () -> Unit,
) {
    val coroutineScope = rememberCoroutineScope()

    val (showExportDialog, setShowExportDialog) = remember { mutableStateOf(false) }

    val downloadMenuItem =
        when (downloadState) {
            Download.STATE_COMPLETED -> {
                Material3MenuItemData(
                    title = { Text(stringResource(R.string.remove_download)) },
                    description = { Text(stringResource(R.string.remove_download_playlist_desc)) },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.offline),
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        onDownload()
                        onDismiss()
                    },
                )
            }

            Download.STATE_QUEUED, Download.STATE_DOWNLOADING -> {
                Material3MenuItemData(
                    title = { Text(stringResource(R.string.downloading)) },
                    description = { Text(stringResource(R.string.download_in_progress_desc)) },
                    icon = {
                        BlazeDownloadLoader(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                        )
                    },
                    onClick = {
                        onDownload()
                        onDismiss()
                    },
                )
            }

            else -> {
                Material3MenuItemData(
                    title = { Text(stringResource(R.string.action_download)) },
                    description = { Text(stringResource(R.string.download_playlist_desc)) },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.download),
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        onDownload()
                        onDismiss()
                    },
                )
            }
        }

    val isYouTubePlaylist = playlist.playlist.browseId != null

    val menuItems =
        buildList {
            add(
                Material3MenuItemData(
                    title = { Text(stringResource(R.string.edit)) },
                    description = { Text(stringResource(R.string.edit_playlist)) },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.edit),
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        onEdit()
                        onDismiss()
                    },
                ),
            )

            // Show sync button only for YouTube playlists
            if (isYouTubePlaylist) {
                add(
                    Material3MenuItemData(
                        title = { Text(stringResource(R.string.action_sync)) },
                        description = { Text(stringResource(R.string.sync_playlist_desc)) },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.sync),
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            onSync()
                            onDismiss()
                        },
                    ),
                )
            }

            add(
                Material3MenuItemData(
                    title = { Text(stringResource(R.string.add_to_queue)) },
                    description = { Text(stringResource(R.string.add_to_queue_desc)) },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.queue_music),
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        onQueue()
                        onDismiss()
                    },
                ),
            )

            add(downloadMenuItem)

            // A playlist of one's own has no link to send; Export below is the way to pass it on
            if (isYouTubePlaylist) {
                add(
                    Material3MenuItemData(
                        title = { Text(stringResource(R.string.share)) },
                        description = { Text(stringResource(R.string.share_playlist_desc)) },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.share),
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            val sendIntent =
                                Intent().apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "https://music.youtube.com/playlist?list=${playlist.playlist.browseId}",
                                    )
                                    type = "text/plain"
                                }
                            context.startActivity(Intent.createChooser(sendIntent, null))
                            onDismiss()
                        },
                    ),
                )
            }

            // Export menu group
            add(
                Material3MenuItemData(
                    title = { Text(stringResource(R.string.export_playlist)) },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.share),
                            contentDescription = null,
                        )
                    },
                    onClick = { setShowExportDialog(true) },
                ),
            )

            add(
                Material3MenuItemData(
                    title = { Text(stringResource(R.string.delete)) },
                    description = { Text(stringResource(R.string.delete_playlist_desc)) },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.delete),
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        onDelete()
                        onDismiss()
                    },
                ),
            )
        }

    Material3MenuGroup(items = menuItems)
    MenuBottomSpace()

    if (showExportDialog) {
        ExportDialog(
            name = playlist.playlist.name,
            coroutineScope = coroutineScope,
            getSongs = { songs.map { it.song.toMediaMetadata() } },
            onDismiss = { setShowExportDialog(false) },
            onDone = onDismiss,
        )
    }
}

/**
 * Menu for Auto Playlist Screen (Liked Songs, Downloaded Songs, etc.)
 */
@Composable
fun AutoPlaylistMenu(
    downloadState: Int,
    onQueue: () -> Unit,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
    songs: List<Song> = emptyList(),
    playlistName: String = "Playlist",
    // Music already sitting on the phone has nowhere to be downloaded to.
    canDownload: Boolean = true,
) {
    val coroutineScope = rememberCoroutineScope()

    val (showExportDialog, setShowExportDialog) = remember { mutableStateOf(false) }

    val downloadMenuItem =
        when (downloadState) {
            Download.STATE_COMPLETED -> {
                Material3MenuItemData(
                    title = { Text(stringResource(R.string.remove_download)) },
                    description = { Text(stringResource(R.string.remove_download_playlist_desc)) },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.offline),
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        onDownload()
                        onDismiss()
                    },
                )
            }

            Download.STATE_QUEUED, Download.STATE_DOWNLOADING -> {
                Material3MenuItemData(
                    title = { Text(stringResource(R.string.downloading)) },
                    description = { Text(stringResource(R.string.download_in_progress_desc)) },
                    icon = {
                        BlazeDownloadLoader(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                        )
                    },
                    onClick = {
                        onDownload()
                        onDismiss()
                    },
                )
            }

            else -> {
                Material3MenuItemData(
                    title = { Text(stringResource(R.string.action_download)) },
                    description = { Text(stringResource(R.string.download_playlist_desc)) },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.download),
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        onDownload()
                        onDismiss()
                    },
                )
            }
        }

    Material3MenuGroup(
        items =
            listOfNotNull(
                Material3MenuItemData(
                    title = { Text(stringResource(R.string.add_to_queue)) },
                    description = { Text(stringResource(R.string.add_to_queue_desc)) },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.queue_music),
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        onQueue()
                        onDismiss()
                    },
                ),
                if (songs.isNotEmpty()) {
                    Material3MenuItemData(
                        title = { Text(stringResource(R.string.export_playlist)) },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.share),
                                contentDescription = null,
                            )
                        },
                        onClick = { setShowExportDialog(true) },
                    )
                } else {
                    null
                },
                downloadMenuItem.takeIf { canDownload },
            ),
    )
    MenuBottomSpace()

    if (showExportDialog) {
        ExportDialog(
            name = playlistName,
            coroutineScope = coroutineScope,
            getSongs = { songs.map { it.toMediaMetadata() } },
            onDismiss = { setShowExportDialog(false) },
            onDone = onDismiss,
        )
    }
}

/**
 * Menu for Top Playlist Screen
 */
@Composable
fun TopPlaylistMenu(
    downloadState: Int,
    onQueue: () -> Unit,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    val downloadMenuItem =
        when (downloadState) {
            Download.STATE_COMPLETED -> {
                Material3MenuItemData(
                    title = { Text(stringResource(R.string.remove_download)) },
                    description = { Text(stringResource(R.string.remove_download_playlist_desc)) },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.offline),
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        onDownload()
                        onDismiss()
                    },
                )
            }

            Download.STATE_QUEUED, Download.STATE_DOWNLOADING -> {
                Material3MenuItemData(
                    title = { Text(stringResource(R.string.downloading)) },
                    description = { Text(stringResource(R.string.download_in_progress_desc)) },
                    icon = {
                        BlazeDownloadLoader(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                        )
                    },
                    onClick = {
                        onDownload()
                        onDismiss()
                    },
                )
            }

            else -> {
                Material3MenuItemData(
                    title = { Text(stringResource(R.string.action_download)) },
                    description = { Text(stringResource(R.string.download_playlist_desc)) },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.download),
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        onDownload()
                        onDismiss()
                    },
                )
            }
        }

    Material3MenuGroup(
        items =
            listOf(
                Material3MenuItemData(
                    title = { Text(stringResource(R.string.add_to_queue)) },
                    description = { Text(stringResource(R.string.add_to_queue_desc)) },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.queue_music),
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        onQueue()
                        onDismiss()
                    },
                ),
                downloadMenuItem,
            ),
    )
    MenuBottomSpace()
}

/** The room the other menus leave at the end of their lists, so the last row clears the navigation bar. */
@Composable
private fun MenuBottomSpace() {
    Spacer(Modifier.height(8.dp + WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()))
}

private fun shareExportFile(
    context: Context,
    uri: Uri,
    mimeType: String,
) {
    val shareIntent =
        Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.export_playlist)))
}

/**
 * Exports a list of songs as CSV or M3U, to the phone or to another app.
 *
 * [getSongs] is asked only when a button is pressed: a YouTube playlist opened from a search has
 * its songs still to load. The menu may be closed by then ([onDone]), so [coroutineScope] is the
 * caller's.
 */
@Composable
fun ExportDialog(
    name: String,
    coroutineScope: CoroutineScope,
    getSongs: suspend () -> List<MediaMetadata>,
    onDismiss: () -> Unit,
    onDone: () -> Unit = onDismiss,
) {
    val context = LocalContext.current
    val (selected, setSelected) = remember { mutableStateOf(ExportFormat.CSV) }

    // [deliver] also gets what to say about the songs left out, if there are any.
    fun export(deliver: (file: File, leftOut: String?) -> Unit) {
        coroutineScope.launch {
            // Getting the songs can fail too, with no connection for one.
            runCatching { getSongs() }
                .mapCatching { songs -> PlaylistExporter.export(context, name, songs, selected).getOrThrow() }
                .onSuccess { export ->
                    val leftOut = export.leftOut.takeIf { it > 0 }
                    deliver(export.file, leftOut?.let { context.getString(R.string.export_left_out, it) })
                }.onFailure { Toast.makeText(context, R.string.export_failed, Toast.LENGTH_SHORT).show() }
        }
        onDone()
    }

    DefaultDialog(
        onDismiss = onDismiss,
        title = { Text(stringResource(R.string.export_playlist)) },
        buttons = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(android.R.string.cancel))
            }
            TextButton(
                onClick = {
                    export { file, leftOut ->
                        val saved = saveToPublicDocuments(context, file, selected.mimeType)
                        val message =
                            if (saved.isSuccess) {
                                listOfNotNull(context.getString(R.string.export_success), leftOut).joinToString("\n")
                            } else {
                                context.getString(R.string.export_failed)
                            }
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    }
                },
            ) {
                Text(text = stringResource(R.string.export_option_save))
            }
            TextButton(
                onClick = {
                    export { file, leftOut ->
                        shareExportFile(context, getExportFileUri(context, file), selected.mimeType)
                        leftOut?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
                    }
                },
            ) {
                Text(text = stringResource(R.string.export_option_share))
            }
        },
        horizontalAlignment = Alignment.Start,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable { setSelected(ExportFormat.CSV) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                RadioButton(selected = selected == ExportFormat.CSV, onClick = null)
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(text = stringResource(R.string.export_as_csv))
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable { setSelected(ExportFormat.M3U) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                RadioButton(selected = selected == ExportFormat.M3U, onClick = null)
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(text = stringResource(R.string.export_as_m3u))
                }
            }
        }
    }
}

/**
 * Menu for Cache Playlist Screen
 */
@Composable
fun CachePlaylistMenu(
    downloadState: Int,
    onQueue: () -> Unit,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    val downloadMenuItem =
        when (downloadState) {
            Download.STATE_COMPLETED -> {
                Material3MenuItemData(
                    title = { Text(stringResource(R.string.remove_download)) },
                    description = { Text(stringResource(R.string.remove_download_playlist_desc)) },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.offline),
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        onDownload()
                        onDismiss()
                    },
                )
            }

            Download.STATE_QUEUED, Download.STATE_DOWNLOADING -> {
                Material3MenuItemData(
                    title = { Text(stringResource(R.string.downloading)) },
                    description = { Text(stringResource(R.string.download_in_progress_desc)) },
                    icon = {
                        BlazeDownloadLoader(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                        )
                    },
                    onClick = {
                        onDownload()
                        onDismiss()
                    },
                )
            }

            else -> {
                Material3MenuItemData(
                    title = { Text(stringResource(R.string.action_download)) },
                    description = { Text(stringResource(R.string.download_playlist_desc)) },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.download),
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        onDownload()
                        onDismiss()
                    },
                )
            }
        }

    Material3MenuGroup(
        items =
            listOf(
                Material3MenuItemData(
                    title = { Text(stringResource(R.string.add_to_queue)) },
                    description = { Text(stringResource(R.string.add_to_queue_desc)) },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.queue_music),
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        onQueue()
                        onDismiss()
                    },
                ),
                downloadMenuItem,
            ),
    )
    MenuBottomSpace()
}
