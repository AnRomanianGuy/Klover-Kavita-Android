package com.romanianguy.klover.ui.reader.book

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VerticalTextTest {
    @Test
    fun cjkAndFullWidthCharactersStandUpright() {
        for (c in "吾輩は猫である。「」ー、ニャー한글ＡＢ１") assertTrue("$c", isUpright(c))
    }

    @Test
    fun latinLettersNumbersAndPlainPunctuationLieOnTheirSide() {
        for (c in "Klover 2026 -,.!?—…") assertFalse("$c", isUpright(c))
    }

    @Test
    fun sidewaysRunsAreTheStretchesBetweenUprightCharacters() {
        val text = "年Klover年2026で"
        assertEquals(listOf(1..6, 8..11), sidewaysRuns(text, 0, text.length))
    }

    @Test
    fun aLineOfOnlyLatinIsOneRunAndOnlyCjkIsNone() {
        assertEquals(listOf(0..4), sidewaysRuns("hello", 0, 5))
        assertEquals(emptyList<IntRange>(), sidewaysRuns("吾輩は猫", 0, 4))
    }

    @Test
    fun aCustomRuleCanMakeLettersStandUpToo() {
        val text = "ab c年"
        assertEquals(emptyList<IntRange>(), sidewaysRuns(text, 0, text.length) { !it.isWhitespace() }.filter { text[it.first] != ' ' })
        assertEquals(listOf(0..3), sidewaysRuns(text, 0, 4))
    }

    @Test
    fun theRunsStayInsideTheRangeAskedFor() {
        val text = "abc年def"
        assertEquals(listOf(2..2), sidewaysRuns(text, 2, 4))
        assertEquals(listOf(4..5), sidewaysRuns(text, 4, 6))
    }

    @Test
    fun aTurnedFrameStartsAtTheRightEdgeOfItsPage() {
        // the first line of the frame (frame y 0) lands against the page's right edge, and frame x runs down the screen
        val first = turnedBox(fx = 10f, fy = 0f, fw = 300f, fh = 20f, pageX = 100f, pageY = 50f, pageW = 400f)
        assertEquals(480f, first.x, 0f)
        assertEquals(60f, first.y, 0f)
        assertEquals(20f, first.w, 0f)
        assertEquals(300f, first.h, 0f)
        // the next line is to the left of it
        val second = turnedBox(fx = 10f, fy = 20f, fw = 300f, fh = 20f, pageX = 100f, pageY = 50f, pageW = 400f)
        assertEquals(460f, second.x, 0f)
    }

    @Test
    fun aTouchOnTheScreenIsMappedBackIntoTheFrame() {
        val b = turnedBox(fx = 0f, fy = 40f, fw = 300f, fh = 20f, pageX = 100f, pageY = 50f, pageW = 400f)
        // the box's top left corner on the screen is the frame's top right: frame x 0 is at the top, frame y 20 at the left
        assertEquals(Offset(0f, 20f), frameOf(b.x, b.y, b.w, Offset(b.x, b.y)))
        assertEquals(Offset(150f, 0f), frameOf(b.x, b.y, b.w, Offset(b.x + b.w, b.y + 150f)))
        assertEquals(Offset(0f, 10f), frameOf(b.x, b.y, b.w, Offset(b.x + 10f, b.y)))
    }

    @Test
    fun everyPlaceInAFramePieceMapsBackFromTheScreen() {
        val b = turnedBox(fx = 70f, fy = 5f, fw = 200f, fh = 30f, pageX = 20f, pageY = 10f, pageW = 500f)
        for ((lx, ly) in listOf(0f to 0f, 200f to 30f, 50f to 12f, 199f to 1f)) {
            // a place lx along the piece and ly from its first line is lx below the box's top and ly left of its right edge
            val onScreen = Offset(b.x + b.w - ly, b.y + lx)
            assertEquals(Offset(lx, ly), frameOf(b.x, b.y, b.w, onScreen))
        }
    }

    @Test
    fun aSectionAsksForVerticalWritingInItsCss() {
        assertTrue(asksForVertical("<style>body{writing-mode: vertical-rl}</style><p>x</p>"))
        assertTrue(asksForVertical("<p style=\"-epub-writing-mode:vertical-rl\">x</p>"))
        assertTrue(asksForVertical("<p style='WRITING-MODE : vertical-lr'>x</p>"))
        assertFalse(asksForVertical("<style>p{writing-mode:horizontal-tb}</style><p>x</p>"))
        assertFalse(asksForVertical("<p>nothing about it</p>"))
    }
}
