/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.FileNotFoundException
import java.io.IOException

/**
 * Reads a song from one place from beginning to end: its download, or the song cache with the
 * network behind it.
 *
 * The player opens a song many times over: a piece at a time from the network, and again after every
 * jump within it. Asked anew each time, a song that finished downloading while it played went on
 * from the download, which can be another file than the one it began with, and broke where the two
 * met. So [isDownloaded] is asked once, at the first read. The player makes a new source each time
 * it starts a song, a repeat or a retry included, and that one asks again.
 */
@UnstableApi
class SongDataSource(
    private val downloaded: DataSource,
    private val streamed: DataSource,
    private val isDownloaded: (mediaId: String) -> Boolean,
) : DataSource {
    class Factory(
        private val downloaded: DataSource.Factory,
        private val streamed: DataSource.Factory,
        private val isDownloaded: (mediaId: String) -> Boolean,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            SongDataSource(downloaded.createDataSource(), streamed.createDataSource(), isDownloaded)
    }

    private var chosen: DataSource? = null

    override fun open(dataSpec: DataSpec): Long {
        val source =
            chosen ?: run {
                val mediaId = dataSpec.key ?: error("No media id")
                (if (isDownloaded(mediaId)) downloaded else streamed).also { chosen = it }
            }
        return orUnreadable { source.open(dataSpec) }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        orUnreadable { checkNotNull(chosen).read(buffer, offset, length) }

    override fun addTransferListener(transferListener: TransferListener) {
        downloaded.addTransferListener(transferListener)
        streamed.addTransferListener(transferListener)
    }

    override fun getUri(): Uri? = chosen?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = chosen?.responseHeaders.orEmpty()

    override fun close() {
        chosen?.close()
    }

    /**
     * A download that cannot be read fails as a missing file, which the player reports at once. Any
     * other error it tries three more times first, some three seconds of silence for a part that is
     * not coming back. A jump past the end of the song says nothing about the file and stays as it is.
     */
    private inline fun <T> orUnreadable(read: () -> T): T =
        try {
            read()
        } catch (e: IOException) {
            if (chosen !== downloaded || DataSourceException.isCausedByPositionOutOfRange(e)) throw e
            throw FileNotFoundException("The download could not be read").apply { initCause(e) }
        }
}
