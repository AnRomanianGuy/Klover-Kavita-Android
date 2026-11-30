package com.romanianguy.klover.ui.reader.book

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.Deflater

class WoffTest {
    private class Part(val tag: String, val data: ByteArray, val packIt: Boolean)

    private fun tagOf(tag: String) = ByteBuffer.wrap(tag.toByteArray()).int

    private fun deflate(data: ByteArray): ByteArray {
        val d = Deflater()
        d.setInput(data)
        d.finish()
        val out = ByteArrayOutputStream()
        val chunk = ByteArray(1024)
        while (!d.finished()) out.write(chunk, 0, d.deflate(chunk))
        d.end()
        return out.toByteArray()
    }

    private fun woff(flavor: Int, parts: List<Part>): ByteArray {
        val packed = parts.map { if (it.packIt) deflate(it.data).takeIf { c -> c.size < it.data.size } ?: it.data else it.data }
        var at = 44 + parts.size * 20
        val body = ByteArrayOutputStream()
        val directory = ByteBuffer.allocate(parts.size * 20)
        parts.forEachIndexed { i, p ->
            directory.putInt(tagOf(p.tag)).putInt(at).putInt(packed[i].size).putInt(p.data.size).putInt(0x01020304 + i)
            body.write(packed[i])
            val pad = (4 - packed[i].size % 4) % 4
            repeat(pad) { body.write(0) }
            at += packed[i].size + pad
        }
        val header = ByteBuffer.allocate(44)
        header.put("wOFF".toByteArray()).putInt(flavor).putInt(at).putShort(parts.size.toShort()).putShort(0)
        return header.array() + directory.array() + body.toByteArray()
    }

    private fun tableOf(sfnt: ByteArray, tag: String): ByteArray? {
        val b = ByteBuffer.wrap(sfnt)
        val count = b.getShort(4).toInt()
        for (i in 0 until count) {
            val entry = 12 + i * 16
            if (b.getInt(entry) == tagOf(tag)) return sfnt.copyOfRange(b.getInt(entry + 8), b.getInt(entry + 8) + b.getInt(entry + 12))
        }
        return null
    }

    private val glyphs = ByteArray(5000) { (it % 7).toByte() }
    private val head = byteArrayOf(1, 2, 3, 4, 5, 6)

    @Test
    fun theTablesComeOutAsTheyWentIn() {
        val sfnt = woffToSfnt(woff(0x00010000, listOf(Part("glyf", glyphs, true), Part("head", head, true))))!!
        assertEquals(0x00010000, ByteBuffer.wrap(sfnt).int)
        assertEquals(2, ByteBuffer.wrap(sfnt).getShort(4).toInt())
        assertArrayEquals(glyphs, tableOf(sfnt, "glyf"))
        assertArrayEquals(head, tableOf(sfnt, "head"))
    }

    @Test
    fun everyTableStartsOnAFourByteBoundary() {
        val sfnt = woffToSfnt(woff(0x4F54544F, listOf(Part("CFF ", glyphs, true), Part("head", head, false))))!!
        val b = ByteBuffer.wrap(sfnt)
        for (i in 0 until 2) assertEquals(0, b.getInt(12 + i * 16 + 8) % 4)
        assertEquals(0x4F54544F, b.int)
    }

    @Test
    fun theDirectoryIsSortedEvenWhenTheFileWasNot() {
        val sfnt = woffToSfnt(woff(0x00010000, listOf(Part("name", head, false), Part("cmap", head, false), Part("OS/2", head, false))))!!
        val b = ByteBuffer.wrap(sfnt)
        val tags = (0 until 3).map { i -> ByteArray(4).also { System.arraycopy(sfnt, 12 + i * 16, it, 0, 4) }.decodeToString() }
        assertEquals(listOf("OS/2", "cmap", "name"), tags)
        assertEquals(32, b.getShort(6).toInt())
        assertEquals(1, b.getShort(8).toInt())
        assertEquals(16, b.getShort(10).toInt())
    }

    @Test
    fun somethingThatIsNotAWoffIsRefused() {
        assertNull(woffToSfnt(ByteArray(100)))
        assertNull(woffToSfnt("wOF2".toByteArray() + ByteArray(100)))
        assertFalse(isWoff1("wOF2".toByteArray()))
        assertTrue(isWoff1("wOFF".toByteArray()))
    }

    @Test
    fun aDamagedFileIsRefusedNotCrashedOn() {
        val good = woff(0x00010000, listOf(Part("glyf", glyphs, true)))
        assertNull(woffToSfnt(good.copyOf(30)))
        val broken = good.copyOf()
        for (i in 70 until broken.size) broken[i] = 0x55
        assertNull(woffToSfnt(broken))
        val cut = good.copyOf(good.size - 10)
        assertNull(woffToSfnt(cut))
    }
}
