package com.romanianguy.klover.ui.reader.book

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.DataFormatException
import java.util.zip.Inflater

// WOFF 1 is an ordinary font file with each table squeezed by zlib. Android reads TrueType and OpenType only, so the
// tables are unpacked into one of those. WOFF 2 (Brotli) is not handled
internal fun isWoff1(head: ByteArray): Boolean =
    head.size >= 4 && head[0] == 'w'.code.toByte() && head[1] == 'O'.code.toByte() && head[2] == 'F'.code.toByte() && head[3] == 'F'.code.toByte()

private const val MAX_FONT_SIZE = 16 * 1024 * 1024

// null when the data is not a WOFF 1 file or is damaged
internal fun woffToSfnt(data: ByteArray): ByteArray? {
    if (!isWoff1(data) || data.size < 44) return null
    val buffer = ByteBuffer.wrap(data)
    val flavor = buffer.getInt(4)
    val tableCount = buffer.getShort(12).toInt() and 0xFFFF
    if (tableCount == 0 || 44 + tableCount * 20 > data.size) return null

    class Table(val tag: Int, val checksum: Int, val bytes: ByteArray)

    val tables = ArrayList<Table>(tableCount)
    var total = 12L + tableCount * 16L
    for (i in 0 until tableCount) {
        val entry = 44 + i * 20
        val offset = buffer.getInt(entry + 4).toLong() and 0xFFFFFFFFL
        val packed = buffer.getInt(entry + 8).toLong() and 0xFFFFFFFFL
        val original = buffer.getInt(entry + 12).toLong() and 0xFFFFFFFFL
        if (offset + packed > data.size || original > MAX_FONT_SIZE || packed > original) return null
        val raw = data.copyOfRange(offset.toInt(), (offset + packed).toInt())
        val bytes = if (packed == original) raw else inflate(raw, original.toInt()) ?: return null
        tables += Table(buffer.getInt(entry), buffer.getInt(entry + 16), bytes)
        total += (original + 3) and 3L.inv()
        if (total > MAX_FONT_SIZE) return null
    }

    // the directory has to be sorted by tag; WOFF already is, but nothing says a damaged file is
    val sorted = tables.sortedBy { it.tag.toLong() and 0xFFFFFFFFL }
    val out = ByteArrayOutputStream(total.toInt())
    val header = ByteBuffer.allocate(12 + sorted.size * 16)
    header.putInt(flavor)
    header.putShort(sorted.size.toShort())
    var power = 1
    var log = 0
    while (power * 2 <= sorted.size) {
        power *= 2
        log++
    }
    header.putShort((power * 16).toShort())
    header.putShort(log.toShort())
    header.putShort((sorted.size * 16 - power * 16).toShort())
    var at = 12 + sorted.size * 16
    for (t in sorted) {
        header.putInt(t.tag)
        header.putInt(t.checksum)
        header.putInt(at)
        header.putInt(t.bytes.size)
        at += (t.bytes.size + 3) and 3.inv()
    }
    out.write(header.array())
    for (t in sorted) {
        out.write(t.bytes)
        repeat(((t.bytes.size + 3) and 3.inv()) - t.bytes.size) { out.write(0) }
    }
    return out.toByteArray()
}

private fun inflate(packed: ByteArray, size: Int): ByteArray? {
    val inflater = Inflater()
    return try {
        inflater.setInput(packed)
        val result = ByteArray(size)
        var done = 0
        while (done < size && !inflater.finished()) {
            val n = inflater.inflate(result, done, size - done)
            if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) return null
            done += n
        }
        result.takeIf { done == size }
    } catch (e: DataFormatException) {
        null
    } finally {
        inflater.end()
    }
}
