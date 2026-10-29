package com.romanianguy.klover.data.covers

import android.graphics.Bitmap
import androidx.core.graphics.scale
import kotlin.math.max
import kotlin.math.min

private const val SAMPLE_W = 64
private const val SAMPLE_H = 96

private const val GREY_SPREAD = 26

// Kavita makes book and PDF covers from the first page: white or grey, and shrunk text is only a haze.
// a real cover has colour, dark areas or solid black art
fun looksLikeTextPage(pixels: IntArray): Boolean {
    if (pixels.isEmpty()) return false
    var grey = 0
    var dark = 0
    var luminance = 0L
    for (p in pixels) {
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        if (max(r, max(g, b)) - min(r, min(g, b)) <= GREY_SPREAD) grey++
        val lum = (r * 299 + g * 587 + b * 114) / 1000
        luminance += lum
        if (lum < 70) dark++
    }
    val n = pixels.size
    val allGrey = grey >= n * 0.97
    val bright = luminance / n >= 190
    val littleBlack = dark <= n * 0.03
    return allGrey && bright && littleBlack
}

private const val PANEL_W = 192
private const val PANEL_H = 288

// ink is anything darker than this on a 0-255 scale; a panel border is thin and softened by shrinking the page
private const val INK = 130

// the shortest line that counts as a panel border, as a share of the page's width or height
private const val BORDER_ACROSS = 0.30f
private const val BORDER_DOWN = 0.15f

// A page of manga panels used as a cover: black and white, with the long straight lines of panel borders both across and
// down. Art with no frame, a text page and a plain dark cover have none, so they are kept
fun looksLikeMangaPanels(pixels: IntArray, width: Int, height: Int): Boolean {
    if (width < 16 || height < 16 || pixels.size < width * height) return false
    if (!looksLikeBlackAndWhitePage(pixels)) return false
    val ink = BooleanArray(width * height) { i ->
        val p = pixels[i]
        (((p shr 16) and 0xFF) * 299 + ((p shr 8) and 0xFF) * 587 + (p and 0xFF) * 114) / 1000 < INK
    }
    val across = borderLines(height, width, (width * BORDER_ACROSS).toInt()) { row, i -> ink[row * width + i] }
    val down = borderLines(width, height, (height * BORDER_DOWN).toInt()) { col, i -> ink[i * width + col] }
    return across >= 2 && down >= 2
}

// how many separate lines have a long run of ink (one gap of a pixel is let through); neighbouring lines count as one
private fun borderLines(lines: Int, length: Int, minRun: Int, ink: (line: Int, index: Int) -> Boolean): Int {
    var found = 0
    var last = -10
    for (line in 0 until lines) {
        var run = 0
        var best = 0
        var gap = 0
        for (i in 0 until length) {
            if (ink(line, i)) {
                run += 1 + gap
                gap = 0
                if (run > best) best = run
            } else if (run > 0 && gap == 0) {
                gap = 1
            } else {
                run = 0
                gap = 0
            }
        }
        if (best >= minRun) {
            if (line - last > 2) found++
            last = line
        }
    }
    return found
}

// hardware bitmaps can't be read, so they're copied to an ordinary one first
fun bitmapLooksLikeMangaPanels(bitmap: Bitmap): Boolean {
    if (bitmap.width < 8 || bitmap.height < 8) return false
    val readable = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return false else bitmap
    val small = readable.scale(PANEL_W, PANEL_H)
    val pixels = IntArray(PANEL_W * PANEL_H)
    small.getPixels(pixels, 0, PANEL_W, 0, 0, PANEL_W, PANEL_H)
    if (small !== readable) small.recycle()
    if (readable !== bitmap) readable.recycle()
    return looksLikeMangaPanels(pixels, PANEL_W, PANEL_H)
}

// hardware bitmaps can't be read, so they're copied to an ordinary one first
fun bitmapLooksLikeTextPage(bitmap: Bitmap): Boolean {
    if (bitmap.width < 8 || bitmap.height < 8) return false
    val readable = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return false else bitmap
    val small = readable.scale(SAMPLE_W, SAMPLE_H)
    val pixels = IntArray(SAMPLE_W * SAMPLE_H)
    small.getPixels(pixels, 0, SAMPLE_W, 0, 0, SAMPLE_W, SAMPLE_H)
    if (small !== readable) small.recycle()
    if (readable !== bitmap) readable.recycle()
    return looksLikeTextPage(pixels)
}

private val verdicts = object : LinkedHashMap<String, Boolean>(256, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?) = size > 600
}

fun cachedTextPageVerdict(url: String): Boolean? = synchronized(verdicts) { verdicts[url] }

private val panelVerdicts = object : LinkedHashMap<String, Boolean>(256, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?) = size > 600
}

fun cachedMangaPageVerdict(url: String): Boolean? = synchronized(panelVerdicts) { panelVerdicts[url] }

fun checkMangaPage(url: String, bitmap: Bitmap): Boolean {
    cachedMangaPageVerdict(url)?.let { return it }
    val verdict = runCatching { bitmapLooksLikeMangaPanels(bitmap) }.getOrDefault(false)
    synchronized(panelVerdicts) { panelVerdicts[url] = verdict }
    return verdict
}

fun checkTextPage(url: String, bitmap: Bitmap): Boolean {
    cachedTextPageVerdict(url)?.let { return it }
    val verdict = runCatching { bitmapLooksLikeTextPage(bitmap) }.getOrDefault(false)
    synchronized(verdicts) { verdicts[url] = verdict }
    return verdict
}
