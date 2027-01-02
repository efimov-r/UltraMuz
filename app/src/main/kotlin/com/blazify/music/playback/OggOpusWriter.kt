/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.random.Random

/**
 * Puts Opus packets into an Ogg file as they are, by RFC 3533 and RFC 7845. [head] is the "OpusHead"
 * packet every such file begins with.
 *
 * Media3 has a muxer for this, but it puts some three seconds of sound in a page, and Android's own
 * player looks for a place by pages: after a jump in such a file it stopped with an error. With pages
 * this short it takes about half a second, and the file comes out no bigger than what YouTube sent.
 */
internal class OggOpusWriter(
    private val out: OutputStream,
    head: ByteArray,
) : Closeable {
    private val serial = Random.nextInt()
    private var sequence = 0

    /** The page being filled: the sizes of its packets, as Ogg writes them, and the packets. */
    private val sizes = ByteArrayOutputStream()
    private val sound = ByteArrayOutputStream()

    /** How much has been written, in samples, and how much of it came before this page. */
    private var position = 0L
    private var pageStart = 0L

    init {
        // Each of the two headers has to have a page to itself.
        add(head)
        writePage(FIRST_PAGE)
        add(noTags())
        writePage()
    }

    fun write(packet: ByteArray) {
        val samples = samplesIn(packet)
        val tooManySizes = sizes.size() + packet.size / 255 + 1 > MAX_SIZES
        if (sizes.size() > 0 && (tooManySizes || position + samples - pageStart > PAGE_SAMPLES)) writePage()
        position += samples
        add(packet)
    }

    /** The last page goes out here, marked as the end. The file is closed even when it does not fit. */
    override fun close() = out.use { writePage(LAST_PAGE) }

    private fun add(packet: ByteArray) {
        repeat(packet.size / 255) { sizes.write(255) }
        sizes.write(packet.size % 255)
        sound.write(packet)
    }

    private fun writePage(kind: Int = 0) {
        val page =
            ByteBuffer
                .allocate(PAGE_HEADER_BYTES + sizes.size() + sound.size())
                .order(ByteOrder.LITTLE_ENDIAN)
                .put("OggS".toByteArray())
                .put(0)
                .put(kind.toByte())
                .putLong(position)
                .putInt(serial)
                .putInt(sequence++)
                .putInt(0) // the checksum, counted with zeros in its place
                .put(sizes.size().toByte())
                .put(sizes.toByteArray())
                .put(sound.toByteArray())
        page.putInt(CHECKSUM_AT, checksum(page.array()))
        out.write(page.array())
        sizes.reset()
        sound.reset()
        pageStart = position
    }

    private companion object {
        /** 0.2 seconds. Opus counts in 48 kHz whatever the sound was recorded at. */
        const val PAGE_SAMPLES = 48_000 / 5

        const val FIRST_PAGE = 2
        const val LAST_PAGE = 4
        const val MAX_SIZES = 255
        const val PAGE_HEADER_BYTES = 27
        const val CHECKSUM_AT = 22

        /** Ogg's own CRC-32: not the one in java.util.zip, which goes through the bits the other way. */
        val CHECKSUMS =
            IntArray(256) {
                var value = it shl 24
                repeat(8) { value = if (value < 0) (value shl 1) xor 0x04c11db7 else value shl 1 }
                value
            }

        fun checksum(bytes: ByteArray): Int {
            var sum = 0
            bytes.forEach { sum = (sum shl 8) xor CHECKSUMS[((sum ushr 24) xor it.toInt()) and 0xff] }
            return sum
        }

        /** The second header. The format requires it, and the real tags are put in afterwards. */
        fun noTags(): ByteArray {
            val writer = "UltraMuz".toByteArray()
            return ByteBuffer
                .allocate(16 + writer.size)
                .order(ByteOrder.LITTLE_ENDIAN)
                .put("OpusTags".toByteArray())
                .putInt(writer.size)
                .put(writer)
                .putInt(0)
                .array()
        }

        /** How long [packet] plays, in samples: its first byte says how long a frame is, and how many there are. */
        fun samplesIn(packet: ByteArray): Int {
            val first = packet[0].toInt() and 0xff
            val kind = first shr 3
            val frame =
                when {
                    kind < 12 -> intArrayOf(480, 960, 1920, 2880)[kind and 3]
                    kind < 16 -> intArrayOf(480, 960)[kind and 1]
                    else -> intArrayOf(120, 240, 480, 960)[kind and 3]
                }
            val frames =
                when (first and 3) {
                    0 -> 1
                    3 -> packet[1].toInt() and 0x3f
                    else -> 2
                }
            return frame * frames
        }
    }
}
