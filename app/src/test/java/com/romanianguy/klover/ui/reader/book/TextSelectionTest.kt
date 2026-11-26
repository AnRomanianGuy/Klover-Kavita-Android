package com.romanianguy.klover.ui.reader.book

import org.junit.Assert.assertEquals
import org.junit.Test

class TextSelectionTest {
    private val text = "First line here.\nSecond one: it's long. And another one.\nThird."

    private fun pick(range: IntRange) = text.substring(range.first, range.last + 1)

    @Test
    fun aWordIsTheLettersAroundTheTouch() {
        assertEquals("Second", pick(wordAround(text, text.indexOf("Second") + 2)))
        assertEquals("line", pick(wordAround(text, text.indexOf("line"))))
    }

    @Test
    fun anApostropheStaysInsideTheWord() {
        assertEquals("it's", pick(wordAround(text, text.indexOf("it's") + 2)))
    }

    @Test
    fun aTouchJustAfterAWordStillTakesIt() {
        assertEquals("here", pick(wordAround(text, text.indexOf("here") + 4 - 1)))
    }

    @Test
    fun aParagraphStopsAtTheLineBreaks() {
        assertEquals("Second one: it's long. And another one.", pick(paragraphAround(text, text.indexOf("long"))))
        assertEquals("Third.", pick(paragraphAround(text, text.length - 1)))
    }

    @Test
    fun theSelectionGrowsFromWordToSentenceToParagraph() {
        val word = wordAround(text, text.indexOf("long"))
        val sentence = widerThan(text, word)
        assertEquals("Second one: it's long.", pick(sentence))
        assertEquals("Second one: it's long. And another one.", pick(widerThan(text, sentence)))
    }

    @Test
    fun emptyTextGivesAnEmptyRange() {
        assertEquals(0 until 0, wordAround("", 3))
        assertEquals(0 until 0, paragraphAround("", 3))
    }
}
