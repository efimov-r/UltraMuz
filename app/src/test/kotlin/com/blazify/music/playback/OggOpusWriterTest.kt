/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.playback

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class OggOpusWriterTest {
    private class Page(
        val kind: Int,
        val position: Long,
        val serial: Int,
        val sequence: Int,
        val packets: List<ByteArray>,
    )

    private val head = "OpusHead and the rest".toByteArray()

    /** A packet of 20 ms, as YouTube's are, filled so that no two are alike. */
    private fun packet(
        size: Int,
        number: Int = 0,
    ) = ByteArray(size) { (it * 7 + number).toByte() }.also { it[0] = (31 shl 3).toByte() }

    private fun write(packets: List<ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        OggOpusWriter(out, head).use { writer -> packets.forEach(writer::write) }
        return out.toByteArray()
    }

    /** Ogg's checksum the long way, a bit at a time. */
    private fun checksum(bytes: ByteArray): Int {
        var sum = 0
        bytes.forEach { byte ->
            sum = sum xor (byte.toInt() shl 24)
            repeat(8) { sum = if (sum < 0) (sum shl 1) xor 0x04c11db7 else sum shl 1 }
        }
        return sum
    }

    /** Takes the file apart by the rules of the format, its checksums included. */
    private fun read(file: ByteArray): List<Page> {
        val pages = mutableListOf<Page>()
        var at = 0
        while (at < file.size) {
            val page = ByteBuffer.wrap(file, at, file.size - at).slice().order(ByteOrder.LITTLE_ENDIAN)
            assertEquals("OggS", String(file, at, 4))
            val count = page.get(26).toInt() and 0xff
            val sizes = List(count) { page.get(27 + it).toInt() and 0xff }
            val end = 27 + count + sizes.sum()

            val bytes = file.copyOfRange(at, at + end)
            repeat(4) { bytes[22 + it] = 0 }
            assertEquals(checksum(bytes), page.getInt(22))

            val packets = mutableListOf<ByteArray>()
            var start = 27 + count
            var size = 0
            sizes.forEach {
                size += it
                if (it < 255) {
                    packets += bytes.copyOfRange(start, start + size)
                    start += size
                    size = 0
                }
            }
            assertEquals(0, size) // no packet runs over into the next page
            pages += Page(page.get(5).toInt(), page.getLong(6), page.getInt(14), page.getInt(18), packets)
            at += end
        }
        return pages
    }

    @Test
    fun `the checksum here is the one the format names`() {
        assertEquals(0x89a1897f.toInt(), checksum("123456789".toByteArray())) // the published check value
    }

    @Test
    fun `every packet comes out as it went in`() {
        // 255 and its multiples end with a zero of their own, and the largest Opus packet takes most of a page.
        val packets = listOf(3, 254, 255, 256, 510, 1275 * 48, 300, 1).mapIndexed { i, size -> packet(size, i) }
        val pages = read(write(packets))
        val sound = pages.drop(2).flatMap { it.packets }
        assertEquals(packets.size, sound.size)
        packets.zip(sound).forEach { (before, after) -> assertArrayEquals(before, after) }
    }

    @Test
    fun `the headers have a page each and the sound begins after them`() {
        val pages = read(write(listOf(packet(300))))
        assertArrayEquals(head, pages[0].packets.single())
        assertEquals("OpusTags", String(pages[1].packets.single(), 0, 8))
        assertEquals(listOf(0L, 0L, 960L), pages.map { it.position })
    }

    @Test
    fun `a page holds a fifth of a second and the last one is marked`() {
        val pages = read(write(List(25) { packet(300, it) }))
        assertEquals(listOf(1, 1, 10, 10, 5), pages.map { it.packets.size })
        assertEquals(listOf(0L, 0L, 9_600L, 19_200L, 24_000L), pages.map { it.position })
        assertEquals(listOf(2, 0, 0, 0, 4), pages.map { it.kind })
        assertEquals(pages.indices.toList(), pages.map { it.sequence })
        assertEquals(1, pages.map { it.serial }.distinct().size)
    }

    @Test
    fun `the length of a packet is read from its beginning`() {
        fun samples(vararg start: Int) = read(write(listOf(ByteArray(10) { (start.getOrNull(it) ?: 0).toByte() }))).last().position
        assertEquals(960L, samples(31 shl 3)) // one frame of 20 ms
        assertEquals(1_920L, samples((31 shl 3) or 1)) // two of them
        assertEquals(2_880L, samples((31 shl 3) or 3, 3)) // as many as the second byte says
        assertEquals(120L, samples(16 shl 3)) // 2.5 ms
        assertEquals(2_880L, samples(3 shl 3)) // 60 ms
        assertEquals(480L, samples(12 shl 3)) // 10 ms
    }

    @Test
    fun `the file is closed even when its last page does not fit`() {
        var closed = false
        var full = false
        val out =
            object : OutputStream() {
                override fun write(byte: Int) {
                    if (full) throw IOException("no space left")
                }

                override fun close() {
                    closed = true
                }
            }
        val writer = OggOpusWriter(out, head)
        writer.write(packet(300))
        full = true
        assertThrows(IOException::class.java) { writer.close() }
        assertTrue(closed)
    }
}
