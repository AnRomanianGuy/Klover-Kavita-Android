package com.romanianguy.klover.data.covers

import kotlin.math.sqrt

private const val MAX_COLOUR_SPREAD = 20.0

// A black and white manga page has no colour of its own, only the paper's tint, which is the same everywhere. A cover's colours
// change across it, so little colour variation means a page (a warm or cool paper tint still counts)
fun looksLikeBlackAndWhitePage(pixels: IntArray): Boolean {
    if (pixels.isEmpty()) return false
    var sumA = 0.0
    var sumB = 0.0
    var squaresA = 0.0
    var squaresB = 0.0
    for (p in pixels) {
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        val a = (r - g).toDouble()
        val c = (g - b).toDouble()
        sumA += a
        sumB += c
        squaresA += a * a
        squaresB += c * c
    }
    val n = pixels.size
    val spreadA = sqrt((squaresA / n - (sumA / n) * (sumA / n)).coerceAtLeast(0.0))
    val spreadB = sqrt((squaresB / n - (sumB / n) * (sumB / n)).coerceAtLeast(0.0))
    return maxOf(spreadA, spreadB) < MAX_COLOUR_SPREAD
}
