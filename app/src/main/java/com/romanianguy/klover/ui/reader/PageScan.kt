package com.romanianguy.klover.ui.reader

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
import coil3.size.Size
import coil3.transform.Transformation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// where a scanned page's content lies, as shares of the page, and the tones that should become black and white
internal class PageScan(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
    val black: Float = 0f,
    val white: Float = 1f,
) {
    val trims: Boolean get() = left > 0f || top > 0f || right < 1f || bottom < 1f
    val stretches: Boolean get() = black > 0f || white < 1f
}

// ink is anything this far from the paper tone
internal const val INK_DIFFERENCE = 0.12f

// a line counts as content with this share of it inked (and at least two pixels), so a speck of dust does not
private const val INK_SHARE = 0.008f

// breathing room left round the content
private const val PADDING = 0.012f

// not worth cropping when the margins add up to less than this of the page, and a crop to less than this of it is a
// page that is mostly empty or a cover, not a margin
private const val WORTH_TRIMMING = 0.97f
private const val LEAST_KEPT = 0.3f

// the tones are only stretched when the page has that much range to start with, and by at most this
private const val LEAST_RANGE = 0.3f

private const val SCAN_EDGE = 200

// [luma] is the page as a [w] x [h] grid of tones from 0 (black) to 1 (white)
internal fun scanPage(luma: FloatArray, w: Int, h: Int): PageScan {
    if (w < 8 || h < 8 || luma.size < w * h) return PageScan()
    val paper = paperTone(luma, w, h)

    val rowInk = IntArray(h)
    val columnInk = IntArray(w)
    for (y in 0 until h) {
        for (x in 0 until w) {
            if (abs(luma[y * w + x] - paper) > INK_DIFFERENCE) {
                rowInk[y]++
                columnInk[x]++
            }
        }
    }
    val rowLeast = max(2, (w * INK_SHARE).toInt())
    val columnLeast = max(2, (h * INK_SHARE).toInt())
    val top = rowInk.indexOfFirst { it >= rowLeast }
    val bottom = rowInk.indexOfLast { it >= rowLeast }
    val left = columnInk.indexOfFirst { it >= columnLeast }
    val right = columnInk.indexOfLast { it >= columnLeast }
    if (top < 0 || left < 0) return PageScan() // nothing on it

    val l = (left.toFloat() / w - PADDING).coerceAtLeast(0f)
    val t = (top.toFloat() / h - PADDING).coerceAtLeast(0f)
    val r = ((right + 1f) / w + PADDING).coerceAtMost(1f)
    val b = ((bottom + 1f) / h + PADDING).coerceAtMost(1f)
    val kept = (r - l) * (b - t)
    val worth = kept < WORTH_TRIMMING && kept >= LEAST_KEPT

    val (black, white) = toneRange(luma, w, h, if (worth) l to t else 0f to 0f, if (worth) r to b else 1f to 1f, paper)
    return if (worth) PageScan(l, t, r, b, black, white) else PageScan(black = black, white = white)
}

// the paper is what the page edge is mostly made of
internal fun paperTone(luma: FloatArray, w: Int, h: Int): Float {
    val ring = max(1, (min(w, h) * 0.02f).toInt())
    val edge = ArrayList<Float>()
    for (y in 0 until h) {
        for (x in 0 until w) {
            if (x < ring || x >= w - ring || y < ring || y >= h - ring) edge += luma[y * w + x]
        }
    }
    edge.sort()
    return edge[edge.size / 2]
}

// ink darker than the page's darkest 1% becomes black, the paper becomes white. A dark page has no paper to take, so
// its own brightest 1% is the white
private fun toneRange(
    luma: FloatArray,
    w: Int,
    h: Int,
    from: Pair<Float, Float>,
    to: Pair<Float, Float>,
    paper: Float,
): Pair<Float, Float> {
    val x0 = (from.first * w).toInt()
    val y0 = (from.second * h).toInt()
    val x1 = (to.first * w).toInt().coerceAtMost(w)
    val y1 = (to.second * h).toInt().coerceAtMost(h)
    val bins = IntArray(256)
    var total = 0
    for (y in y0 until y1) {
        for (x in x0 until x1) {
            bins[(luma[y * w + x] * 255f).toInt().coerceIn(0, 255)]++
            total++
        }
    }
    if (total == 0) return 0f to 1f
    fun percentile(share: Float): Float {
        val target = (total * share).toInt()
        var seen = 0
        for (i in 0..255) {
            seen += bins[i]
            if (seen > target) return i / 255f
        }
        return 1f
    }
    val black = percentile(0.01f)
    val white = if (paper >= 0.6f) paper else percentile(0.99f)
    return if (white - black < LEAST_RANGE || (black < 0.03f && white > 0.97f)) 0f to 1f else black to white
}

// the page as a small grid of tones
internal fun Bitmap.grayGrid(edge: Int = SCAN_EDGE): Triple<FloatArray, Int, Int> {
    val scale = min(1f, edge.toFloat() / max(width, height))
    val w = max(1, (width * scale).toInt())
    val h = max(1, (height * scale).toInt())
    val small = if (w == width && h == height) this else Bitmap.createScaledBitmap(this, w, h, true)
    val pixels = IntArray(w * h)
    small.getPixels(pixels, 0, w, 0, 0, w, h)
    if (small !== this) small.recycle()
    val luma = FloatArray(w * h) { i ->
        val c = pixels[i]
        (0.299f * ((c shr 16) and 0xFF) + 0.587f * ((c shr 8) and 0xFF) + 0.114f * (c and 0xFF)) / 255f
    }
    return Triple(luma, w, h)
}

// crops the empty margin of a page and stretches its tones, once, when the page is decoded
internal class PageTransformation(private val trim: Boolean, private val stretch: Boolean) : Transformation() {
    override val cacheKey = "page:trim=$trim:stretch=$stretch:v1"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap = withContext(Dispatchers.Default) {
        val source = if (input.config == Bitmap.Config.HARDWARE) input.copy(Bitmap.Config.ARGB_8888, false) else input
        val (luma, w, h) = source.grayGrid()
        val scan = scanPage(luma, w, h)
        val crop = trim && scan.trims
        val levels = stretch && scan.stretches
        if (!crop && !levels) return@withContext input

        val from = if (crop) {
            Rect(
                (scan.left * source.width).toInt(),
                (scan.top * source.height).toInt(),
                (scan.right * source.width).toInt().coerceAtMost(source.width),
                (scan.bottom * source.height).toInt().coerceAtMost(source.height),
            )
        } else {
            Rect(0, 0, source.width, source.height)
        }
        val out = Bitmap.createBitmap(from.width(), from.height(), Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        if (levels) paint.colorFilter = ColorMatrixColorFilter(levelsMatrix(scan.black, scan.white))
        Canvas(out).drawBitmap(source, from, Rect(0, 0, out.width, out.height), paint)
        out
    }
}

// the tone [black] becomes black and [white] becomes white, in between stays in proportion
private fun levelsMatrix(black: Float, white: Float): ColorMatrix {
    val scale = 1f / (white - black)
    val shift = -black * scale * 255f
    return ColorMatrix(
        floatArrayOf(
            scale, 0f, 0f, 0f, shift,
            0f, scale, 0f, 0f, shift,
            0f, 0f, scale, 0f, shift,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
}

// how comic pages are drawn: [trim] and [auto] change the decoded page, [contrast] and [brightness] (percent) are
// applied as the page is drawn, so moving them is instant
@Immutable
data class ImageTreatment(
    val trim: Boolean = false,
    val auto: Boolean = false,
    val contrast: Int = 0,
    val brightness: Int = 0,
) {
    internal val transformation: Transformation? get() = if (trim || auto) PageTransformation(trim, auto) else null

    // contrast turns round the middle grey, brightness moves everything
    fun filter(): ColorFilter? {
        if (contrast == 0 && brightness == 0) return null
        val factor = 1f + contrast / 100f
        val shift = (0.5f * (1f - factor) + brightness / 100f) * 255f
        return ColorFilter.colorMatrix(
            ComposeColorMatrix(
                floatArrayOf(
                    factor, 0f, 0f, 0f, shift,
                    0f, factor, 0f, 0f, shift,
                    0f, 0f, factor, 0f, shift,
                    0f, 0f, 0f, 1f, 0f,
                ),
            ),
        )
    }
}

val LocalImageTreatment = staticCompositionLocalOf { ImageTreatment() }

// The look for a page whose scan is known but which is drawn as it is (a PDF page is drawn by the app, not decoded through
// [PageTransformation]): the stretched tones and the touch-up as one colour filter. Null when nothing changes
internal fun ImageTreatment.filter(scan: PageScan?): ColorFilter? {
    val levels = auto && scan != null && scan.stretches
    if (!levels && contrast == 0 && brightness == 0) return null
    var scale = 1f
    var shift = 0f
    if (levels && scan != null) {
        scale = 1f / (scan.white - scan.black)
        shift = -scan.black * scale * 255f
    }
    val factor = 1f + contrast / 100f
    val adjust = (0.5f * (1f - factor) + brightness / 100f) * 255f
    val total = scale * factor
    val move = shift * factor + adjust
    return ColorFilter.colorMatrix(
        ComposeColorMatrix(
            floatArrayOf(
                total, 0f, 0f, 0f, move,
                0f, total, 0f, 0f, move,
                0f, 0f, total, 0f, move,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
}
