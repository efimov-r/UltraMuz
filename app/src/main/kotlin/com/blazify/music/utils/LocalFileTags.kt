/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.utils

import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.Process
import android.provider.MediaStore
import com.kyant.taglib.Picture
import com.kyant.taglib.TagLib
import timber.log.Timber
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import kotlin.math.abs

/**
 * What to change in a file on the phone. Null leaves that part as the file has it, and an empty
 * text takes it out of the file. [fileName] goes without its extension, which never changes.
 */
data class FileChanges(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val fileName: String? = null,
) {
    val isEmpty get() = title == null && artist == null && album == null && fileName == null
}

enum class FileChangeResult {
    DONE,

    /** The file is of a kind that holds no tags, so only its name could be changed. */
    NO_TAGS,
    FAILED,
}

/**
 * Reads and writes what a music file on the phone says about itself.
 *
 * Android can only read tags, and it does not write them for anybody, so this is done with TagLib.
 * The files belong to whatever app put them there: Android asks the person before each change, see
 * [permissionToWrite].
 */
object LocalFileTags {
    private const val TAG = "LocalFileTags"
    private const val TITLE = "TITLE"
    private const val ARTIST = "ARTIST"
    private const val ALBUM = "ALBUM"

    /** Tags move a file's length by milliseconds; more than this means the sound was damaged. */
    private const val LENGTH_TOLERANCE_MS = 1000L

    private const val COVER_QUALITY = 95

    data class Tags(
        val title: String?,
        val artist: String?,
        val album: String?,
    )

    /** What the file says, or null when files of its kind hold no tags. */
    fun read(
        context: Context,
        uri: Uri,
    ): Tags? =
        runCatching {
            // TagLib closes the descriptor it is given.
            val fd = context.contentResolver.openFileDescriptor(uri, "r")?.detachFd() ?: return null
            TagLib.getMetadata(fd, readPictures = false)?.propertyMap?.toTags()
        }.onFailure { Timber.tag(TAG).w(it, "could not read the tags of $uri") }
            .getOrNull()

    /** The file's name with its extension. */
    fun fileName(
        context: Context,
        uri: Uri,
    ): String? =
        runCatching {
            context.contentResolver
                .query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()

    /**
     * Android's own question, "Allow this app to modify this audio file?", or null when there is
     * nothing to ask. A yes lasts until the app is closed.
     */
    fun permissionToWrite(
        context: Context,
        uri: Uri,
    ): IntentSender? {
        val granted =
            context.checkUriPermission(uri, Process.myPid(), Process.myUid(), Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        if (granted == PackageManager.PERMISSION_GRANTED) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return MediaStore.createWriteRequest(context.contentResolver, listOf(uri)).intentSender
        }
        return try {
            context.contentResolver.openFileDescriptor(uri, "rw")?.close()
            null
        } catch (e: RecoverableSecurityException) {
            e.userAction.actionIntent.intentSender
        }
    }

    /** Makes [changes] in the file itself. */
    fun write(
        context: Context,
        uri: Uri,
        changes: FileChanges,
    ): FileChangeResult =
        runCatching {
            val name = fileName(context, uri) ?: return FileChangeResult.FAILED
            val extension = name.substringAfterLast('.', "")

            val current = read(context, uri)
            val asksForTags = !changes.copy(fileName = null).isEmpty
            // Cut short at its very start, a file reads as one that holds no tags.
            val unfinished = readyCopy(context, uri, extension).exists()
            val copy =
                if (unfinished || (current != null && asksForTags)) {
                    prepareCopy(context, uri, extension, changes)
                } else {
                    null
                }

            val target =
                try {
                    // The name goes first. Android reads a file again by itself soon after it is
                    // written to, and one renamed before that is gone from where it looks: it then
                    // forgets the song, and the likes and playlists here go by its number for it.
                    changes.fileName
                        ?.let { if (extension.isEmpty()) it else "$it.$extension" }
                        ?.takeIf { it != name }
                        ?.let { rename(context, uri, it) }
                    copy?.let {
                        context.contentResolver.openOutputStream(uri, "rwt") ?: error("the file would not open for writing")
                    }
                } catch (e: Exception) {
                    // The file's inside is as it was. Left behind, a longer copy would pass for its mend.
                    if (copy?.mends == false) copy.file.delete()
                    throw e
                }
            if (copy != null && target != null) {
                target.use { to -> copy.file.inputStream().use { it.copyTo(to) } }
                copy.file.delete()
            }
            if (current == null && !unfinished && asksForTags) FileChangeResult.NO_TAGS else FileChangeResult.DONE
        }.onFailure { Timber.tag(TAG).w(it, "could not change $uri") }
            .getOrDefault(FileChangeResult.FAILED)

    /**
     * Writes [fields], by their names in TagLib, and the picture in [cover] into [file], one of the
     * app's own that nobody else has seen yet. It throws when they did not go in whole or the sound
     * changed, and the file is then of no use.
     */
    fun fill(
        file: File,
        fields: Map<String, List<String>>,
        cover: File?,
    ) {
        val lengthBefore = length { it.setDataSource(file.path) }

        val tags = TagLib.getMetadata(file.descriptor(), readPictures = false)?.propertyMap ?: error("no tags")
        fields.forEach { (key, values) -> tags[key] = values.toTypedArray() }
        check(TagLib.savePropertyMap(file.descriptor(), tags)) { "TagLib did not save" }
        val picture = cover?.let(::picture)
        if (picture != null) {
            check(TagLib.savePictures(file.descriptor(), arrayOf(picture))) { "TagLib did not save the cover" }
        }

        val saved = TagLib.getMetadata(file.descriptor(), readPictures = picture != null) ?: error("no tags")
        fields.forEach { (key, values) ->
            val back = saved.propertyMap[key]?.toList()
            check(back == values) { "$key came back as $back and not $values" }
        }
        check(picture == null || saved.pictures.singleOrNull()?.data.contentEquals(picture.data)) { "the cover came back changed" }
        val lengthAfter = length { it.setDataSource(file.path) }
        check(abs(lengthAfter - lengthBefore) <= LENGTH_TOLERANCE_MS) { "the sound changed" }
    }

    /**
     * The picture in [cover] the way files hold one. In an .m4a that is a JPEG or a PNG, so any other
     * is made into a JPEG. Null when it is no picture at all: the song is worth keeping without it.
     */
    private fun picture(cover: File): Picture? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(cover.path, bounds)
        // Android shows the picture of an .opus file only when it is called just that.
        val kind = "Front Cover"
        bounds.outMimeType
            ?.takeIf { it == "image/jpeg" || it == "image/png" }
            ?.let { return Picture(cover.readBytes(), "", kind, it) }
        val bitmap = BitmapFactory.decodeFile(cover.path) ?: return null
        val jpeg = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, COVER_QUALITY, it) }
        return Picture(jpeg.toByteArray(), "", kind, "image/jpeg")
    }

    private fun rename(
        context: Context,
        uri: Uri,
        name: String,
    ) {
        val values = ContentValues()
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name)
        // A name already taken gets "(1)" from Android, and signs a name cannot hold become "_".
        check(context.contentResolver.update(uri, values, null, null) > 0) { "the file was not renamed" }
    }

    /** A song with its new tags, ready to go over the file. [mends] when the file itself is cut short. */
    private class ReadyCopy(
        val file: File,
        val mends: Boolean,
    )

    /**
     * Tags sit in front of the sound in most files, so new ones usually mean writing the whole file
     * again. That is done in a copy inside the app, which is checked and only then put over the
     * file. The copy stays until the file is whole: if the app is stopped halfway, saving again
     * starts from the copy and not from the half that is left.
     */
    private fun prepareCopy(
        context: Context,
        uri: Uri,
        extension: String,
        changes: FileChanges,
    ): ReadyCopy {
        val resolver = context.contentResolver
        val ready = readyCopy(context, uri, extension)
        val draft = File(ready.parentFile, "${ready.nameWithoutExtension}.draft.$extension")
        ready.parentFile?.mkdirs()

        val size = resolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: error("the file is gone")
        // Only a file cut short is mended from the copy. A whole one has been changed since.
        if (ready.exists() && size >= ready.length()) ready.delete()
        val mending = ready.exists()

        try {
            val source: InputStream =
                if (mending) ready.inputStream() else resolver.openInputStream(uri) ?: error("the file is gone")
            source.use { from -> draft.outputStream().use { from.copyTo(it) } }
            val lengthBefore = length { it.setDataSource(draft.path) }

            val tags = TagLib.getMetadata(draft.descriptor(), readPictures = false)?.propertyMap ?: error("no tags")
            // Everything else the file says, its cover included, stays as it is.
            tags.change(TITLE, changes.title)
            tags.change(ARTIST, changes.artist)
            tags.change(ALBUM, changes.album)
            check(TagLib.savePropertyMap(draft.descriptor(), tags)) { "TagLib did not save" }

            val saved = TagLib.getMetadata(draft.descriptor(), readPictures = false)?.propertyMap?.toTags()
            check(saved == tags.toTags()) { "the tags did not come back as written" }
            val lengthAfter = length { it.setDataSource(draft.path) }
            check(abs(lengthAfter - lengthBefore) <= LENGTH_TOLERANCE_MS) { "the sound changed" }
            check(draft.renameTo(ready)) { "no room for the copy" }
        } finally {
            draft.delete()
        }

        return ReadyCopy(ready, mending)
    }

    private fun readyCopy(
        context: Context,
        uri: Uri,
        extension: String,
    ) = File(File(context.filesDir, "tag_edits"), "${ContentUris.parseId(uri)}.$extension")

    private fun File.descriptor() = ParcelFileDescriptor.open(this, ParcelFileDescriptor.MODE_READ_WRITE).detachFd()

    private fun length(open: (MediaMetadataRetriever) -> Unit): Long =
        MediaMetadataRetriever().use { retriever ->
            open(retriever)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        }

    private fun HashMap<String, Array<String>>.change(
        key: String,
        value: String?,
    ) {
        when {
            value == null -> return
            value.isBlank() -> remove(key)
            else -> put(key, arrayOf(value))
        }
    }

    private fun Map<String, Array<String>>.toTags() = Tags(text(TITLE), text(ARTIST), text(ALBUM))

    private fun Map<String, Array<String>>.text(key: String) =
        get(key)?.filter { it.isNotBlank() }?.joinToString()?.takeIf { it.isNotBlank() }
}
