package com.romanianguy.klover.data.covers

import kotlin.math.sqrt

private const val MAX_COLOUR_SPREAD = 20.0

// A page of a black and white manga used as a volume's cover has no colour of its own: what tint it has is the paper's, the
// same everywhere, so the colour hardly varies from pixel to pixel. A cover has colours that change across it. Greys with
// a warm or cool paper tint count as black and white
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
