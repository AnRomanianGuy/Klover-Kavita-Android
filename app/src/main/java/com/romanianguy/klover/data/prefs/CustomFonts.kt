package com.romanianguy.klover.data.prefs

import android.graphics.Typeface
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private const val MAX_FONT_BYTES = 25L * 1024 * 1024
private val EXTENSIONS = setOf("ttf", "otf")

// the file name a picked font is kept under, or null when it isn't a ttf or otf
fun safeFontName(display: String?): String? {
    val raw = display?.substringAfterLast('/')?.trim().orEmpty()
    val extension = raw.substringAfterLast('.', "").lowercase()
    if (extension !in EXTENSIONS) return null
    val stem = raw.substringBeforeLast('.').filter { it.isLetterOrDigit() || it in " -_()" }.trim().take(60)
    return if (stem.isEmpty()) null else "$stem.$extension"
}

fun fontLabel(name: String): String = name.substringBeforeLast('.')

// fonts the reader picked, copied into the app so they stay after the original is moved
class CustomFonts(private val folder: File) {
    private val listed = MutableStateFlow(scan())
    val names: StateFlow<List<String>> = listed

    fun file(name: String): File? = File(folder, name).takeIf { name.isNotEmpty() && safeFontName(name) == name && it.isFile }

    // blocking; returns the stored name, or null when the file is missing, too big or not a usable font
    fun import(display: String?, open: () -> InputStream?): String? {
        val name = safeFontName(display) ?: return null
        folder.mkdirs()
        val part = File(folder, "$name.part")
        try {
            val copied = open()?.use { input -> part.outputStream().use { copyWithin(input, it, MAX_FONT_BYTES) } } ?: false
            if (!copied || !usable(part)) return null
            val target = File(folder, name)
            target.delete()
            if (!part.renameTo(target)) return null
            listed.value = scan()
            return name
        } finally {
            part.delete()
        }
    }

    fun remove(name: String) {
        file(name)?.delete()
        listed.value = scan()
    }

    private fun scan(): List<String> =
        folder.listFiles()?.map { it.name }?.filter { safeFontName(it) == it }?.sortedBy { it.lowercase() }.orEmpty()

    private fun usable(file: File): Boolean = runCatching { Typeface.Builder(file).build() != null }.getOrDefault(false)
}

// false when the source is longer than the limit
internal fun copyWithin(input: InputStream, output: OutputStream, limit: Long): Boolean {
    val buffer = ByteArray(16 * 1024)
    var total = 0L
    while (true) {
        val read = input.read(buffer)
        if (read < 0) return true
        total += read
        if (total > limit) return false
        output.write(buffer, 0, read)
    }
}
