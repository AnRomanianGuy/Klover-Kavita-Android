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
        assertEquals(emptyList<IntRange>(), sidewaysRuns(text, 0, text.length) { !Character.isWhitespace(it) }.filter { text[it.first] != ' ' })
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

    @Test
    fun aTwoDigitNumberAmongJapaneseStandsInOneCell() {
        val text = "2026年12月5日の10時"
        // 2026 is too long, 12 and 10 are two digits, 5 is one
        assertEquals(listOf(5 until 7, 11 until 13), tateChuYoko(text, 0, text.length).map { it.first until it.last + 1 }.filter { it.first >= 5 })
        assertEquals(listOf(5 until 7, 11 until 13), tateChuYoko(text, 0, text.length).map { it.first until it.last + 1 })
    }

    @Test
    fun aNumberInsideAWordOrCutByALineEndIsLeftAlone() {
        assertEquals(emptyList<IntRange>(), tateChuYoko("abc12def", 0, 8))
        assertEquals(emptyList<IntRange>(), tateChuYoko("A1B", 0, 3))
        // the line ends between the digits of a longer number
        assertEquals(emptyList<IntRange>(), tateChuYoko("日123日", 0, 3))
    }

    @Test
    fun theDigitsOfAGroupedNumberAreNotLeftInTheSidewaysPart() {
        val text = "日12日"
        val runs = sidewaysRuns(text, 0, text.length, also = { it in 1..2 })
        assertEquals(emptyList<IntRange>(), runs)
    }

    @Test
    fun aNumberWithADecimalPointOrColonIsNotTwoDigitsInACell() {
        assertEquals(emptyList<IntRange>(), tateChuYoko("日3.14日", 0, 6))
        assertEquals(emptyList<IntRange>(), tateChuYoko("日12.5日", 0, 6))
        assertEquals(emptyList<IntRange>(), tateChuYoko("日12:30日", 0, 7))
        assertEquals(listOf(1..2), tateChuYoko("日12,日", 0, 5))
    }

    @Test
    fun charactersBeyondTheFirstPlaneStandUprightAsOne() {
        val kanji = "𠮷"
        assertEquals(2, kanji.length)
        assertTrue(isUprightCode(kanji.codePointAt(0)))
        assertTrue(hasUpright("a${kanji}b"))
        assertFalse(hasUpright("a😀b"))
        // the pair is never cut: the runs on either side of it are whole
        assertEquals(listOf(0..0, 3..3), sidewaysRuns("a${kanji}b", 0, 4))
    }

    @Test
    fun aKanaMarkStaysWithItsBaseCharacter() {
        assertFalse(isUpright('゙'))
        assertFalse(isUpright('゚'))
        val text = "がぱ"
        assertEquals(emptyList<IntRange>(), sidewaysRuns(text, 0, text.length))
        // after a letter the mark is part of the sideways letter
        assertEquals(listOf(0..1), sidewaysRuns("a゙", 0, 2))
    }

    @Test
    fun anAccentAndAnEmojiAreEachOneCharacterForLetters() {
        val all = { cp: Int -> !Character.isWhitespace(cp) }
        assertEquals(2, clusterEnd("éx", 0, 3))
        assertEquals(2, clusterEnd("😀x", 0, 3))
        assertEquals(emptyList<IntRange>(), sidewaysRuns("é😀", 0, 4, stands = all))
        assertEquals(listOf(2..2), sidewaysRuns("é ", 0, 3, stands = all))
    }

    @Test
    fun aJoinedEmojiSequenceIsOneCharacterAndNeverRunsPastTheEnd() {
        val family = "👨‍👩"
        assertEquals(5, clusterEnd(family + "x", 0, 6))
        assertEquals(2, clusterEnd(family, 0, 2))
        assertEquals(listOf("あ", "😀", "é"), characterStrings("あ😀é"))
    }

    @Test
    fun aReadingLongerThanItsBaseShrinksToFitDownToAFloor() {
        assertEquals(1f, rubyScale(2, 100f, 20f), 0f)
        assertEquals(0.75f, rubyScale(4, 60f, 20f), 0.0001f)
        assertEquals(0.95f, rubyScale(3, 59f, 20f), 0.0001f)
        // too long even at the floor: it stops shrinking there
        assertEquals(0.6f, rubyScale(10, 60f, 20f), 0.0001f)
        assertEquals(0.6f, rubyScale(0, 60f, 20f), 0.0001f)
    }
}
