package com.romanianguy.klover.data.covers

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageCoverTest {
    private val w = 64
    private val h = 96
    private fun argb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    private fun fill(f: (x: Int, y: Int) -> Int) = IntArray(w * h) { f(it % w, it / w) }

    @Test
    fun aGreyMangaPageIsBlackAndWhite() {
        val page = fill { x, y -> if ((x / 8 + y / 8) % 3 == 0) argb(20, 20, 20) else argb(240, 240, 240) }
        assertTrue(looksLikeBlackAndWhitePage(page))
    }

    @Test
    fun aPageOnYellowedPaperStillIs() {
        // the paper's warm tint is the same all over, the ink is dark: the colour hardly changes from pixel to pixel
        val page = fill { x, y -> if ((x / 6 + y / 6) % 3 == 0) argb(30, 28, 24) else argb(238, 228, 205) }
        assertTrue(looksLikeBlackAndWhitePage(page))
    }

    @Test
    fun aColourCoverIsNot() {
        val cover = fill { x, y ->
            when {
                y < 30 -> argb(70, 140, 220)
                x < 24 -> argb(220, 90, 60)
                else -> argb(240, 210, 90)
            }
        }
        assertFalse(looksLikeBlackAndWhitePage(cover))
    }

    @Test
    fun noPixelsIsNot() {
        assertFalse(looksLikeBlackAndWhitePage(IntArray(0)))
    }
}
