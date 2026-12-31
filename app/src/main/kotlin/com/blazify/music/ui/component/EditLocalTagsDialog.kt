/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.component

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.blazify.music.LocalDatabase
import com.blazify.music.LocalPlayerConnection
import com.blazify.music.R
import com.blazify.music.db.entities.Song
import com.blazify.music.utils.FileChangeResult
import com.blazify.music.utils.FileChanges
import com.blazify.music.utils.LocalFileTags
import com.blazify.music.utils.LocalMusic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Correct what a file on the phone calls itself.
 *
 * Music that arrives on a phone rather than from a catalogue is often named
 * by whatever put it there, so a song can sit in the library as
 * AUD-20260905-WA0014 with no artist at all and no way to say otherwise.
 *
 * The file itself is changed, its tags and its name, so every other player
 * shows the same. Android asks about each change, since the files belong to
 * the app that put them there. A field left empty is taken out of the file.
 */
@Composable
fun EditLocalTagsDialog(
    song: Song,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val coroutineScope = rememberCoroutineScope()
    val uri = song.song.localPath?.toUri() ?: return

    // As they were when the dialog opened: a cover found meanwhile updates the song, and that must
    // not take back what is being typed.
    val shownTitle = rememberSaveable { song.song.title }
    val shownArtist = rememberSaveable { song.artists.firstOrNull()?.name.orEmpty() }
    val shownAlbum = rememberSaveable { song.song.albumName.orEmpty() }
    var title by rememberSaveable { mutableStateOf(shownTitle) }
    var artist by rememberSaveable { mutableStateOf(shownArtist) }
    var album by rememberSaveable { mutableStateOf(shownAlbum) }

    var file by rememberSaveable { mutableStateOf<String?>(null) }
    var fileName by rememberSaveable { mutableStateOf("") }
    val extension = file?.substringAfterLast('.', "").orEmpty()
    val shownFileName = nameOf(file)

    // What the file itself says; nothing for a kind of file that holds no tags.
    var tags by remember { mutableStateOf<LocalFileTags.Tags?>(null) }
    var fileRead by remember { mutableStateOf(false) }

    LaunchedEffect(uri) {
        tags = withContext(Dispatchers.IO) { LocalFileTags.read(context, uri) }
        if (file == null) {
            file = withContext(Dispatchers.IO) { LocalFileTags.fileName(context, uri) }
            fileName = nameOf(file)
        }
        fileRead = true
    }

    var saving by remember { mutableStateOf(false) }

    /**
     * What to write: the fields that were changed, and those the file does not have. An artist read
     * off the file's name or an album found online stand here like any other, and other players
     * would go on not knowing them. A field left alone is not written over the file's own, which
     * may say more than is shown, such as two artists apart.
     */
    fun changes(): FileChanges {
        fun changed(
            typed: String,
            shown: String,
            own: (LocalFileTags.Tags) -> String?,
        ) = typed.trim().takeIf { it != shown || (it.isNotEmpty() && tags?.let { inFile -> own(inFile) == null } == true) }

        // An album with an id that the file does not name is only the folder's name.
        val folderAlbum = song.song.albumId != null && album.trim() == shownAlbum
        return FileChanges(
            title = changed(title, shownTitle) { it.title },
            artist = changed(artist, shownArtist) { it.artist },
            album = if (folderAlbum) null else changed(album, shownAlbum) { it.album },
            fileName = fileName.trim().takeIf { it != shownFileName },
        )
    }

    fun save() {
        saving = true
        val changes = changes()
        coroutineScope.launch {
            val result =
                playerConnection.withFileReleased(song.id) {
                    LocalMusic(context.applicationContext, database).changeFile(song.id, changes)
                }
            when (result) {
                FileChangeResult.DONE -> Unit
                FileChangeResult.NO_TAGS ->
                    Toast.makeText(context, R.string.edit_file_no_tags, Toast.LENGTH_LONG).show()
                FileChangeResult.FAILED ->
                    Toast.makeText(context, R.string.edit_file_failed, Toast.LENGTH_LONG).show()
            }
            saving = false
            // What was typed stays on the screen when it did not get into the file.
            if (result != FileChangeResult.FAILED) onSaved()
        }
    }

    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { answer ->
            if (answer.resultCode == Activity.RESULT_OK) save()
        }

    fun askAndSave() {
        coroutineScope.launch {
            runCatching { withContext(Dispatchers.IO) { LocalFileTags.permissionToWrite(context, uri) } }
                .onSuccess { question ->
                    if (question == null) save() else permission.launch(IntentSenderRequest.Builder(question).build())
                }.onFailure {
                    Timber.tag("EditLocalTagsDialog").w(it, "Android would not ask about $uri")
                    Toast.makeText(context, R.string.edit_file_failed, Toast.LENGTH_LONG).show()
                }
        }
    }

    DefaultDialog(
        onDismiss = onDismiss,
        modifier = Modifier.imePadding(),
        title = { Text(stringResource(R.string.edit_tags)) },
        buttons = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
            TextButton(
                enabled = !saving && fileRead && file != null && title.isNotBlank() && fileName.isNotBlank(),
                onClick = { if (changes().isEmpty) onDismiss() else askAndSave() },
            ) {
                Text(stringResource(R.string.edit_tags_save))
            }
        },
    ) {
        Column(
            modifier =
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(stringResource(R.string.edit_tags_title)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = artist,
                onValueChange = { artist = it },
                label = { Text(stringResource(R.string.edit_tags_artist)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = album,
                onValueChange = { album = it },
                label = { Text(stringResource(R.string.edit_tags_album)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = fileName,
                onValueChange = { fileName = it },
                label = { Text(stringResource(R.string.edit_file_name)) },
                suffix = { if (extension.isNotEmpty()) Text(".$extension") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            // Never on its own: a file in an album is often "03 - Song", and the number would go.
            TextButton(
                enabled = title.isNotBlank() && artist.isNotBlank(),
                onClick = {
                    // A song with no tags is shown by its file's name, which may well have the artist in it.
                    val byArtist = "${artist.trim()} - "
                    fileName = byArtist + title.trim().removePrefix(byArtist)
                },
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(stringResource(R.string.edit_file_name_fill))
            }

            Text(
                text = stringResource(R.string.edit_file_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** A file's name without its extension. */
private fun nameOf(file: String?) = file?.substringBeforeLast('.').orEmpty()
