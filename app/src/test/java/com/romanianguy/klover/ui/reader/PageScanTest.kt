package com.romanianguy.klover.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class PageScanTest {
    private val w = 100
    private val h = 150

    private fun page(paper: Float, block: (Int, Int) -> Float?): FloatArray =
        FloatArray(w * h) { i -> block(i % w, i / w) ?: paper }

    private fun art(x0: Int, y0: Int, x1: Int, y1: Int, tone: Float = 0.1f): (Int, Int) -> Float? =
        { x, y -> if (x in x0 until x1 && y in y0 until y1) tone else null }

    @Test
    fun aMarginAroundTheArtIsCroppedWithABitOfRoomLeft() {
        val scan = scanPage(page(1f, art(20, 30, 80, 120)), w, h)
        assertTrue(scan.trims)
        assertEquals(0.20f - 0.012f, scan.left, 0.011f)
        assertEquals(0.80f + 0.012f, scan.right, 0.011f)
        assertEquals(0.20f - 0.012f, scan.top, 0.011f)
        assertEquals(0.80f + 0.012f, scan.bottom, 0.011f)
    }

    @Test
    fun aPageThatIsAlreadyFullIsLeftAlone() {
        val scan = scanPage(page(1f, art(1, 1, 99, 149)), w, h)
        assertFalse(scan.trims)
    }

    @Test
    fun aBlankPageIsLeftAlone() {
        val scan = scanPage(page(1f) { _, _ -> null }, w, h)
        assertFalse(scan.trims)
        assertFalse(scan.stretches)
    }

    @Test
    fun aPageThatIsMostlyEmptyIsNotShrunkToAScrap() {
        val scan = scanPage(page(1f, art(45, 70, 55, 80)), w, h)
        assertFalse(scan.trims)
    }

    @Test
    fun aSpeckOfDustInTheMarginDoesNotCountAsContent() {
        val dust = art(2, 3, 3, 4)
        val real = art(20, 30, 80, 120)
        val scan = scanPage(page(1f) { x, y -> dust(x, y) ?: real(x, y) }, w, h)
        assertEquals(0.19f, scan.left, 0.015f)
        assertEquals(0.19f, scan.top, 0.015f)
    }

    @Test
    fun scannerNoiseInTheMarginDoesNotCountAsContent() {
        val noise = Random(7)
        val real = art(20, 30, 80, 120)
        val scan = scanPage(page(0.95f) { x, y -> real(x, y) ?: (0.95f + (noise.nextFloat() - 0.5f) * 0.1f) }, w, h)
        assertEquals(0.19f, scan.left, 0.02f)
        assertEquals(0.19f, scan.top, 0.02f)
    }

    @Test
    fun greyPaperBecomesWhiteAndFadedInkBecomesBlack() {
        val scan = scanPage(page(0.85f, art(20, 30, 80, 120, tone = 0.25f)), w, h)
        assertTrue(scan.stretches)
        assertEquals(0.85f, scan.white, 0.01f)
        assertEquals(0.25f, scan.black, 0.02f)
    }

    @Test
    fun aPageWithGoodToneIsNotStretched() {
        val scan = scanPage(page(1f, art(20, 30, 80, 120, tone = 0f)), w, h)
        assertFalse(scan.stretches)
    }

    @Test
    fun aPageWithTooLittleRangeIsNotStretched() {
        val scan = scanPage(page(0.55f, art(20, 30, 80, 120, tone = 0.45f)), w, h)
        assertFalse(scan.stretches)
    }

    @Test
    fun aDarkPageUsesItsOwnBrightestToneAsWhite() {
        val scan = scanPage(page(0.1f, art(20, 30, 80, 120, tone = 0.7f)), w, h)
        assertTrue(scan.white in 0.6f..0.75f)
    }

    @Test
    fun aDegenerateGridSaysNothing() {
        val scan = scanPage(FloatArray(4), 2, 2)
        assertFalse(scan.trims)
        assertFalse(scan.stretches)
        assertFalse(scanPage(FloatArray(10), 100, 100).trims)
    }

    @Test
    fun theTouchUpFilterIsNothingWhenNothingIsSet() {
        assertEquals(null, ImageTreatment().filter())
        assertTrue(ImageTreatment(contrast = 20).filter() != null)
        assertTrue(ImageTreatment(brightness = -10).filter() != null)
    }

    @Test
    fun onlyTrimAndAutoChangeTheDecodedPage() {
        assertEquals(null, ImageTreatment(contrast = 30, brightness = 10).transformation)
        assertTrue(ImageTreatment(trim = true).transformation != null)
        assertEquals(ImageTreatment(trim = true, auto = false).transformation, ImageTreatment(trim = true).transformation)
        assertFalse(ImageTreatment(trim = true).transformation == ImageTreatment(auto = true).transformation)
    }

    @Test
    fun aPageDrawnAsItIsGetsAFilterOnlyWhenSomethingChanges() {
        val stretched = PageScan(black = 0.2f, white = 0.9f)
        assertEquals(null, ImageTreatment().filter(stretched))
        assertEquals(null, ImageTreatment(auto = true).filter(PageScan()))
        assertEquals(null, ImageTreatment(auto = true).filter(null))
        assertTrue(ImageTreatment(auto = true).filter(stretched) != null)
        assertTrue(ImageTreatment(contrast = 10).filter(null) != null)
        // the tones are only stretched when the reader asked for it
        assertEquals(null, ImageTreatment(trim = true).filter(stretched))
    }
}
