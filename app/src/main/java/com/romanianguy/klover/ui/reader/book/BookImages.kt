package com.romanianguy.klover.ui.reader.book

import android.graphics.BitmapFactory
import android.graphics.fonts.Font
import androidx.compose.ui.unit.IntSize
import com.romanianguy.klover.data.downloads.LocalResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

// the links Kavita wrote (book-resources?file=..., sometimes without a scheme or relative); a downloaded book
// answers from disk, otherwise the app's own client fetches them
internal class BookImages(
    serverUrl: String,
    private val client: OkHttpClient,
    private val cacheDir: File? = null,
    private val local: (rawQuery: String?) -> LocalResource?,
) {
    private val base: HttpUrl? = "${serverUrl.trimEnd('/')}/".toHttpUrlOrNull()
    private val sizes = ConcurrentHashMap<String, IntSize>()

    private fun resolve(src: String): HttpUrl? = base?.resolve(src)

    private fun localFile(url: HttpUrl): LocalResource? =
        if (url.encodedPath.contains("book-resources", ignoreCase = true)) local(url.encodedQuery) else null

    fun model(src: String): Any? {
        val url = resolve(src) ?: return null
        return localFile(url)?.file ?: url.toString()
    }

    // the file of a font the book brings, fetched once and kept; null if it can't be had or Android can't read it.
    // Fonts over 8 MB are refused
    suspend fun fontFile(src: String): File? {
        val url = resolve(src) ?: return null
        val file = localFile(url)?.file ?: fetched(url) ?: return null
        return unpacked(file)?.takeIf { validFont(it) }
    }

    // a WOFF file is turned into a TrueType or OpenType one that Android can read, kept beside the fetched fonts
    private suspend fun unpacked(file: File): File? = withContext(Dispatchers.IO) {
        // the same size limit as a fetched font
        if (file.length() > MAX_FONT_BYTES) return@withContext null
        val head = try {
            file.inputStream().use { it.readNBytes(4) }
        } catch (e: IOException) {
            return@withContext null
        }
        if (!isWoff1(head)) return@withContext file
        val dir = cacheDir?.let { File(it, "book-fonts") } ?: return@withContext null
        val key = MessageDigest.getInstance("SHA-256").digest("${file.absolutePath}|${file.length()}|${file.lastModified()}".toByteArray())
            .take(12).joinToString("") { "%02x".format(it) }
        val target = File(dir, "$key.sfnt")
        if (target.isFile && target.length() > 0) return@withContext target
        try {
            val sfnt = woffToSfnt(file.readBytes()) ?: return@withContext null
            dir.mkdirs()
            val temp = File(dir, target.name + ".tmp")
            temp.writeBytes(sfnt)
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            target
        } catch (e: IOException) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    private suspend fun fetched(url: HttpUrl): File? {
        val dir = cacheDir?.let { File(it, "book-fonts") } ?: return null
        val key = MessageDigest.getInstance("SHA-256").digest(url.toString().toByteArray()).take(12).joinToString("") { "%02x".format(it) }
        val target = File(dir, "$key.font")
        if (target.isFile && target.length() > 0) return target
        return withContext(Dispatchers.IO) {
            try {
                dir.mkdirs()
                val response = client.newCall(Request.Builder().url(url).build()).await()
                response.use { r ->
                    if (!r.isSuccessful) return@withContext null
                    val temp = File(dir, target.name + ".tmp")
                    var total = 0L
                    r.body.byteStream().use { input ->
                        temp.outputStream().use { out ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                total += n
                                if (total > MAX_FONT_BYTES) {
                                    temp.delete()
                                    return@withContext null
                                }
                                out.write(buffer, 0, n)
                            }
                        }
                    }
                    if (!temp.renameTo(target)) {
                        temp.copyTo(target, overwrite = true)
                        temp.delete()
                    }
                    target
                }
            } catch (e: IOException) {
                null
            }
        }
    }

    // check now; a bad font would only fail later, during layout
    private fun validFont(file: File): Boolean = try {
        Font.Builder(file).build()
        true
    } catch (e: Exception) {
        false
    }

    suspend fun size(src: String): IntSize? {
        sizes[src]?.let { return it }
        val url = resolve(src) ?: return null
        val found = withContext(Dispatchers.IO) {
            // a connection that drops while the start of the file is read leaves the size unknown, nothing worse
            try {
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                val file = localFile(url)?.file
                val head: ByteArray = if (file != null) {
                    file.inputStream().use { it.readNBytes(HEAD_BYTES) }
                } else {
                    client.newCall(Request.Builder().url(url).build()).await().use { r ->
                        if (!r.isSuccessful) return@withContext null
                        r.body.byteStream().readNBytes(HEAD_BYTES)
                    }
                }
                BitmapFactory.decodeByteArray(head, 0, head.size, options)
                if (options.outWidth > 0 && options.outHeight > 0) {
                    IntSize(options.outWidth, options.outHeight)
                } else {
                    svgFileSize(head.decodeToString())
                }
            } catch (e: IOException) {
                null
            }
        }
        if (found != null) sizes[src] = found
        return found
    }
}

private const val HEAD_BYTES = 64 * 1024
private const val MAX_FONT_BYTES = 8L * 1024 * 1024

internal fun svgFileSize(head: String): IntSize? {
    val tag = Regex("<svg\\b[^>]*>", RegexOption.IGNORE_CASE).find(head)?.value ?: return null
    fun attr(name: String) = Regex("[\\s\"']$name\\s*=\\s*[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE).find(tag)?.groupValues?.get(1)
    fun px(value: String?) = value?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && !it.endsWith("%") }
        ?.let { it.removeSuffix("px").toFloatOrNull() ?: lengthEm(it)?.times(16f) }
    val box = attr("viewBox")?.trim()?.split(Regex("[\\s,]+"))?.mapNotNull { it.toFloatOrNull() }.orEmpty()
    var w = px(attr("width"))
    var h = px(attr("height"))
    val vw = box.getOrNull(2)
    val vh = box.getOrNull(3)
    if (vw != null && vh != null && vw > 0f && vh > 0f) {
        if (w == null && h == null) {
            w = vw
            h = vh
        } else if (w != null && h == null) {
            h = w * vh / vw
        } else if (h != null && w == null) {
            w = h * vw / vh
        }
    }
    return IntSize((w ?: 300f).toInt().coerceAtLeast(1), (h ?: 150f).toInt().coerceAtLeast(1))
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (continuation.isActive) continuation.resumeWith(Result.failure(e))
        }

        override fun onResponse(call: Call, response: Response) {
            if (continuation.isActive) continuation.resume(response) else response.close()
        }
    })
}
