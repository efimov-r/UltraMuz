/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.MediaFormatUtil
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.muxer.BufferInfo
import androidx.media3.muxer.Mp4Muxer
import androidx.media3.muxer.SeekableMuxerOutput
import java.io.EOFException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer

/**
 * Makes an ordinary music file of a downloaded song. YouTube sends sound in containers meant for
 * streaming, which many players do not read. The sound itself goes over as it is, packet by packet:
 * Opus into an .opus file and AAC into an .m4a.
 */
@OptIn(UnstableApi::class)
internal object SongRepack {
    /** The last packet begins a little before the end. Short by more than this, part of the song is missing. */
    private const val LENGTH_TOLERANCE_US = 1_000_000L

    /** Far more than one packet of sound ever takes. */
    private const val PACKET_BYTES = 1 shl 20

    /**
     * Writes the finished download of [id] from [downloads] into [folder] and returns the file. It
     * throws when that cannot be done, and nothing is left behind then.
     */
    fun repack(
        downloads: Cache,
        id: String,
        folder: File,
    ): File {
        val extractor = MediaExtractor()
        try {
            return CachedSong(downloads, id).use { song ->
                extractor.setDataSource(song)
                val format = extractor.selectSound()
                // By the sound itself and not by what the library says: that is about the file looked
                // up last, and the one downloaded can be another.
                val extension =
                    when (val kind = format.getString(MediaFormat.KEY_MIME)) {
                        MediaFormat.MIMETYPE_AUDIO_OPUS -> "opus"
                        MediaFormat.MIMETYPE_AUDIO_AAC -> "m4a"
                        else -> throw IOException("No file to put $kind in")
                    }
                folder.mkdirs()
                val file = File(folder, "$id.$extension")
                var done = false
                try {
                    val end = if (extension == "opus") extractor.writeOgg(format, file) else extractor.writeMp4(format, file)
                    checkWhole(song, format, end)
                    done = true
                } finally {
                    if (!done) file.delete()
                }
                file
            }
        } finally {
            extractor.release()
        }
    }

    private fun MediaExtractor.selectSound(): MediaFormat {
        val track =
            (0 until trackCount).firstOrNull {
                getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")
            } ?: throw IOException("No sound in the download")
        selectTrack(track)
        return getTrackFormat(track)
    }

    /**
     * Android takes a part it could not read for the end of the song and says nothing, so a damaged
     * download came out as a shorter song that looked like a whole one.
     */
    private fun checkWhole(
        song: CachedSong,
        format: MediaFormat,
        endUs: Long?,
    ) {
        song.failure?.let { throw IOException("The download could not be read", it) }
        if (endUs == null) throw IOException("No sound in the download")
        if (!format.containsKey(MediaFormat.KEY_DURATION)) return
        val length = format.getLong(MediaFormat.KEY_DURATION)
        if (length - endUs > LENGTH_TOLERANCE_US) throw IOException("The sound ends at $endUs us of $length")
    }

    private fun MediaExtractor.writeOgg(
        format: MediaFormat,
        file: File,
    ): Long? {
        val head = format.getByteBuffer("csd-0")?.bytes()
        if (head == null || !head.decodeToString().startsWith("OpusHead")) throw IOException("No Opus header")
        return OggOpusWriter(FileOutputStream(file).buffered(), head).use { writer ->
            forEachPacket { packet, _ -> writer.write(packet.bytes()) }
        }
    }

    private fun MediaExtractor.writeMp4(
        format: MediaFormat,
        file: File,
    ): Long? =
        Mp4Muxer
            .Builder(SeekableMuxerOutput.of(FileOutputStream(file)))
            // Room kept at the front for a file that plays while it loads made it 7% bigger, and
            // packets written one at a time 2%. In batches they have to be copied: one buffer serves all.
            .setAttemptStreamableOutputEnabled(false)
            .setSampleBatchingEnabled(true)
            .setSampleCopyingEnabled(true)
            .build()
            .use { muxer ->
                val track = muxer.addTrack(MediaFormatUtil.createFormatFromMediaFormat(format))
                // The times go over as they are. The silence an encoder puts in front of the sound comes
                // before zero, and that is how players are told to skip it.
                forEachPacket { packet, timeUs ->
                    muxer.writeSampleData(track, packet, BufferInfo(timeUs, packet.remaining(), C.BUFFER_FLAG_KEY_FRAME))
                }
            }

    /** Goes through the sound and returns when its last packet begins, or null when there is none. */
    private inline fun MediaExtractor.forEachPacket(onPacket: (packet: ByteBuffer, timeUs: Long) -> Unit): Long? {
        val buffer = ByteBuffer.allocateDirect(PACKET_BYTES)
        var end: Long? = null
        while (true) {
            buffer.clear()
            val size = readSampleData(buffer, 0)
            if (size < 0) return end
            buffer.position(0)
            buffer.limit(size)
            end = sampleTime
            onPacket(buffer, sampleTime)
            advance()
        }
    }

    private fun ByteBuffer.bytes() = ByteArray(remaining()).also { get(it) }
}

/**
 * The song [id] in [cache], for Android to read as one file. A song over 5 MB is kept in several, and
 * putting them together first would take its size on the phone once more.
 */
@OptIn(UnstableApi::class)
internal class CachedSong(
    cache: Cache,
    private val id: String,
) : MediaDataSource() {
    /** Where its length was never written down, the song is what there is of it from the beginning. */
    private val length = cache.savedLength(id) ?: cache.getCachedLength(id, 0, Long.MAX_VALUE).coerceAtLeast(0)

    // With no source behind it, a missing part is an error.
    private val source = CacheDataSource(cache, null)

    /** Where [source] goes on from, or -1 when it has to be opened anew. */
    private var next = -1L

    /** What went wrong the first time something did: whoever reads the song through Android is not told. */
    @Volatile
    var failure: Exception? = null
        private set

    override fun getSize(): Long = length

    override fun readAt(
        position: Long,
        buffer: ByteArray,
        offset: Int,
        size: Int,
    ): Int {
        if (size == 0) return 0
        if (position >= length) return -1
        try {
            if (position != next) {
                next = -1
                source.close()
                source.open(DataSpec.Builder().setUri(id).setKey(id).setPosition(position).build())
            }
            // One read stops where a piece ends, and a short answer can pass for the end of the song.
            val wanted = minOf(size.toLong(), length - position).toInt()
            var read = 0
            while (read < wanted) {
                val count = source.read(buffer, offset + read, wanted - read)
                if (count == C.RESULT_END_OF_INPUT) throw EOFException("$id ends at ${position + read} of $length")
                read += count
            }
            next = position + read
            return read
        } catch (e: Exception) {
            next = -1
            failure = failure ?: e
            throw e
        }
    }

    override fun close() = source.close()
}
