/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.utils

import android.content.Context
import android.net.Uri
import java.io.File

/**
 * The artist pages opened last, kept so that one opened again shows at once, and without a
 * connection too.
 *
 * They used to be saved in the database, one for every artist ever looked at: nothing took them out
 * and each backup carried them. Here only the newest stay, and the phone may clear them when it
 * runs out of space.
 */
object KeptArtistPages {
    internal const val MOST_PAGES = 100

    private fun dir(context: Context) = File(context.cacheDir, "artist_pages")

    private fun file(context: Context, artistId: String) = File(dir(context), Uri.encode(artistId))

    fun read(context: Context, artistId: String): String? =
        runCatching { file(context, artistId).takeIf { it.isFile }?.readText() }.getOrNull()

    fun write(context: Context, artistId: String, page: String) {
        runCatching {
            dir(context).mkdirs()
            val file = file(context, artistId)
            val tmp = File(file.path + ".tmp")
            tmp.writeText(page)
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
            dir(context).listFiles().orEmpty()
                .sortedByDescending { it.lastModified() }
                .drop(MOST_PAGES)
                .forEach { it.delete() }
        }
    }

    fun forget(context: Context) {
        runCatching { dir(context).deleteRecursively() }
    }
}
