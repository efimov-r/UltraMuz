package com.blazify.music.utils

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.blazify.music.models.MediaMetadata
import java.io.File
import java.io.IOException

/** The files a list of songs can be exported to. */
enum class ExportFormat(
    val extension: String,
    val mimeType: String,
) {
    CSV("csv", "text/csv"),
    M3U("m3u", "audio/x-mpegurl"),
}

object PlaylistExporter {
    /** An exported [file], and how many songs were [leftOut] of it. */
    data class Export(
        val file: File,
        val leftOut: Int,
    )

    fun export(
        context: Context,
        playlistName: String,
        songs: List<MediaMetadata>,
        format: ExportFormat,
    ): Result<Export> =
        runCatching {
            val listed = withLinks(songs)
            // A file without a single song in it used to be reported as a playlist exported.
            if (listed.isEmpty()) throw IOException("No songs to export")
            val content =
                when (format) {
                    ExportFormat.CSV -> csv(listed)
                    ExportFormat.M3U -> m3u(listed)
                }
            val file = createExportFile(context, exportFileName(playlistName, format)).apply { writeText(content) }
            Export(file, leftOut = songs.size - listed.size)
        }

    /**
     * The songs that can be found again by what is written down, which is their YouTube ID. A file
     * on the phone has none, and its line was a link that led nowhere.
     */
    internal fun withLinks(songs: List<MediaMetadata>): List<MediaMetadata> = songs.filterNot { LocalMusic.isLocal(it.id) }

    internal fun csv(songs: List<MediaMetadata>): String =
        buildString {
            append("Title,Artist,Album,YouTube Video ID\n")
            songs.forEach { song ->
                append("\"${song.title.replace("\"", "\"\"")}\"")
                append(",")
                append("\"${song.artists.joinToString("; ") { it.name.replace("\"", "\"\"") }}\"")
                append(",")
                append("\"${song.album?.title?.replace("\"", "\"\"") ?: ""}\"")
                append(",")
                append(song.id)
                append("\n")
            }
        }

    /**
     * Every song gets its link on a line of its own. A line starting with # is a comment to other
     * players: with the ID in one, a YouTube playlist opened there as an empty list.
     */
    internal fun m3u(songs: List<MediaMetadata>): String =
        buildString {
            append("#EXTM3U\n")
            songs.forEach { song ->
                append("#EXTINF:${song.duration},")
                append("${song.artists.joinToString(";") { it.name }} - ${song.title}")
                append("\n")
                append("https://youtube.com/watch?v=${song.id}\n")
            }
        }

    /** A slash in the name would make everything before it a folder, which isn't there to save to. */
    internal fun exportFileName(
        playlistName: String,
        format: ExportFormat,
    ): String = "${playlistName.replace('/', '_')}.${format.extension}"
}

private fun createExportFile(
    context: Context,
    filename: String,
): File {
    // Create directory if it doesn't exist
    val exportDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), "UltraMuzExports")
    if (!exportDir.exists()) {
        exportDir.mkdirs()
    }

    // Create file with unique name (add timestamp if file exists)
    val baseFilename = filename.substringBeforeLast('.')
    val extension = filename.substringAfterLast('.', "")
    var exportFile = File(exportDir, filename)
    var counter = 1

    while (exportFile.exists()) {
        val newFilename =
            if (extension.isNotEmpty()) {
                "${baseFilename}_$counter.$extension"
            } else {
                "${baseFilename}_$counter"
            }
        exportFile = File(exportDir, newFilename)
        counter++
    }

    exportFile.createNewFile()
    return exportFile
}

fun getExportFileUri(
    context: Context,
    file: File,
): Uri =
    FileProvider.getUriForFile(
        context,
        "${context.packageName}.FileProvider",
        file,
    )

/**
 * Copy a generated export file into the public Documents/UltraMuzExports folder using MediaStore (scoped storage).
 * Returns the Uri to the public copy on success.
 */
fun saveToPublicDocuments(
    context: Context,
    source: File,
    mimeType: String,
    subdirectory: String = "UltraMuzExports",
): Result<Uri> {
    return try {
        val resolver = context.contentResolver
        val relativePath = Environment.DIRECTORY_DOCUMENTS + "/" + subdirectory

        val values =
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, source.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

        // Use the primary external volume for generic files
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val destUri =
            resolver.insert(collection, values)
                ?: return Result.failure(IOException("Failed to create destination in MediaStore"))

        resolver.openOutputStream(destUri)?.use { out ->
            source.inputStream().use { input ->
                input.copyTo(out)
            }
        } ?: return Result.failure(IOException("Failed to open output stream for MediaStore uri"))

        // Mark as not pending so it becomes visible
        val complete = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        resolver.update(destUri, complete, null, null)

        Result.success(destUri)
    } catch (e: Exception) {
        Result.failure(e)
    }
}
