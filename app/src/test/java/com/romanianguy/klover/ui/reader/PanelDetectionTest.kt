package com.romanianguy.klover.ui.reader

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelDetectionTest {
    private val w = 200
    private val h = 300

    // a panel is a block of pixels; [border] draws only its edge, with the paper left inside
    private class Box(val x0: Int, val y0: Int, val x1: Int, val y1: Int, val border: Int = 0, val tone: Float = 0.2f)

    private fun page(paper: Float, vararg boxes: Box): FloatArray = FloatArray(w * h) { i ->
        val x = i % w
        val y = i / w
        var tone = paper
        for (b in boxes) {
            if (x !in b.x0 until b.x1 || y !in b.y0 until b.y1) continue
            val inside = b.border == 0 ||
                x < b.x0 + b.border || x >= b.x1 - b.border || y < b.y0 + b.border || y >= b.y1 - b.border
            if (inside) tone = b.tone
        }
        tone
    }

    private fun panels(pixels: FloatArray, rtl: Boolean = false) = detectPanels(pixels, w, h, rtl)

    private fun Rect.near(x0: Int, y0: Int, x1: Int, y1: Int) =
        kotlin.math.abs(left - x0.toFloat() / w) < 0.03f && kotlin.math.abs(top - y0.toFloat() / h) < 0.03f &&
            kotlin.math.abs(right - x1.toFloat() / w) < 0.03f && kotlin.math.abs(bottom - y1.toFloat() / h) < 0.03f

    @Test
    fun threeStackedPanelsComeTopToBottom() {
        val found = panels(page(1f, Box(10, 10, 190, 90), Box(10, 100, 190, 200), Box(10, 210, 190, 290)))
        assertNotNull(found)
        assertEquals(3, found!!.size)
        assertTrue(found[0].near(10, 10, 190, 90))
        assertTrue(found[1].near(10, 100, 190, 200))
        assertTrue(found[2].near(10, 210, 190, 290))
    }

    @Test
    fun aGridReadsLeftToRightThenDown() {
        val grid = page(1f, Box(10, 10, 95, 140), Box(105, 10, 190, 140), Box(10, 160, 95, 290), Box(105, 160, 190, 290))
        val found = panels(grid)!!
        assertEquals(4, found.size)
        assertTrue(found[0].near(10, 10, 95, 140))
        assertTrue(found[1].near(105, 10, 190, 140))
        assertTrue(found[2].near(10, 160, 95, 290))
        assertTrue(found[3].near(105, 160, 190, 290))
    }

    @Test
    fun aGridForMangaReadsRightToLeftThenDown() {
        val grid = page(1f, Box(10, 10, 95, 140), Box(105, 10, 190, 140), Box(10, 160, 95, 290), Box(105, 160, 190, 290))
        val found = panels(grid, rtl = true)!!
        assertEquals(4, found.size)
        assertTrue(found[0].near(105, 10, 190, 140))
        assertTrue(found[1].near(10, 10, 95, 140))
        assertTrue(found[2].near(105, 160, 190, 290))
        assertTrue(found[3].near(10, 160, 95, 290))
    }

    @Test
    fun aTallPanelBesideTwoShortOnesKeepsTheStackTogether() {
        val staggered = page(1f, Box(10, 10, 95, 290), Box(105, 10, 190, 140), Box(105, 160, 190, 290))
        val found = panels(staggered)!!
        assertEquals(3, found.size)
        assertTrue(found[0].near(10, 10, 95, 290))
        assertTrue(found[1].near(105, 10, 190, 140))
        assertTrue(found[2].near(105, 160, 190, 290))
        val manga = panels(staggered, rtl = true)!!
        assertTrue(manga[0].near(105, 10, 190, 140))
        assertTrue(manga[1].near(105, 160, 190, 290))
        assertTrue(manga[2].near(10, 10, 95, 290))
    }

    @Test
    fun aSplashPageIsOnePanelSoThereIsNothingToStepThrough() {
        assertNull(panels(page(1f, Box(10, 10, 190, 290))))
    }

    @Test
    fun aBlankPageHasNoPanels() {
        assertNull(panels(page(1f)))
    }

    @Test
    fun panelsOnADarkPageAreFoundToo() {
        val found = panels(page(0.05f, Box(10, 10, 190, 140, tone = 0.8f), Box(10, 160, 190, 290, tone = 0.8f)))!!
        assertEquals(2, found.size)
        assertTrue(found[0].near(10, 10, 190, 140))
    }

    @Test
    fun aPageNumberInTheMarginIsNotAPanel() {
        val found = panels(page(1f, Box(10, 10, 190, 140), Box(10, 150, 190, 280), Box(95, 288, 105, 296)))!!
        assertEquals(2, found.size)
    }

    @Test
    fun anEmptyPanelWithJustAFrameStaysOne() {
        val framed = page(1f, Box(10, 10, 190, 140, border = 2), Box(10, 160, 190, 290, border = 2))
        val found = panels(framed)!!
        assertEquals(2, found.size)
        assertTrue(found[0].near(10, 10, 190, 140))
    }

    @Test
    fun aHairlineGapIsNotAGutter() {
        // one white row through a panel is a highlight, not a gap between panels
        val pixels = page(1f, Box(10, 10, 190, 290))
        for (x in 10 until 190) pixels[150 * w + x] = 1f
        assertNull(panels(pixels))
    }

    @Test
    fun everyPanelStaysInsideThePage() {
        val found = panels(page(1f, Box(0, 0, 100, 150), Box(100, 150, 200, 300), Box(110, 0, 200, 140)))
        found?.forEach {
            assertTrue(it.left >= 0f && it.top >= 0f && it.right <= 1f && it.bottom <= 1f)
        }
    }

    @Test
    fun aTinyGridGivesNothing() {
        assertNull(detectPanels(FloatArray(100) { 1f }, 10, 10, false))
    }
}
