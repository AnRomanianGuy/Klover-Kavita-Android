package com.romanianguy.klover.data.covers

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaPanelsTest {
    private val w = 192
    private val h = 288
    private val paper = (0xFF shl 24) or (240 shl 16) or (240 shl 8) or 240
    private val ink = (0xFF shl 24) or (20 shl 16) or (20 shl 8) or 20

    private fun page(draw: (x: Int, y: Int) -> Boolean) = IntArray(w * h) { if (draw(it % w, it / w)) ink else paper }

    // a frame of two rows by two columns of panels, borders three pixels thick, a gutter between
    private fun framed(x: Int, y: Int): Boolean {
        val inColumn = x in 10..92 || x in 100..182
        val inRow = y in 10..140 || y in 148..278
        if (!inColumn || !inRow) return false
        val left = x == 10 || x == 100
        val right = x == 92 || x == 182
        val top = y == 10 || y == 148
        val bottom = y == 140 || y == 278
        return (x - 10 in 0..2 || x - 100 in 0..2 || 92 - x in 0..2 && inColumn || 182 - x in 0..2) ||
            (y - 10 in 0..2 || y - 148 in 0..2 || 140 - y in 0..2 || 278 - y in 0..2) || left || right || top || bottom
    }

    @Test
    fun aPageOfFramedPanelsIsFound() {
        assertTrue(looksLikeMangaPanels(page(::framed), w, h))
    }

    @Test
    fun aFullPageIllustrationWithoutFramesIsKept() {
        // screentone dots and a big blot of ink, but no long straight lines
        val art = page { x, y -> (x % 6 == 0 && y % 6 == 0) || ((x - 96) * (x - 96) + (y - 140) * (y - 140) < 1500) }
        assertFalse(looksLikeMangaPanels(art, w, h))
    }

    @Test
    fun aColourCoverWithAFrameIsKept() {
        val cover = IntArray(w * h) {
            val x = it % w
            val y = it / w
            val border = x < 4 || x > w - 5 || y < 4 || y > h - 5 || x == 96 || y == 140
            if (border) (0xFF shl 24) or (200 shl 16) or (40 shl 8) or 40 else (0xFF shl 24) or (70 shl 16) or (150 shl 8) or 220
        }
        assertFalse(looksLikeMangaPanels(cover, w, h))
    }

    @Test
    fun aSolidBlackOrWhitePageIsKept() {
        assertFalse(looksLikeMangaPanels(IntArray(w * h) { ink }, w, h))
        assertFalse(looksLikeMangaPanels(IntArray(w * h) { paper }, w, h))
    }

    @Test
    fun tooSmallOrShortInputIsKept() {
        assertFalse(looksLikeMangaPanels(IntArray(0), 0, 0))
        assertFalse(looksLikeMangaPanels(IntArray(10), w, h))
    }
}
