package com.romanianguy.klover.ui.reader.book

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookSearchTest {
    private val text = "The Quick brown fox.\nJumped over the lazy dog. Café au lait, the QUICK way."

    @Test
    fun foldingKeepsEveryPositionWhileTakingOffCaseAndAccents() {
        val folded = folded(text)
        assertEquals(text.length, folded.length)
        assertEquals(text.indexOf("Café"), folded.indexOf("cafe"))
        assertEquals("the quick brown fox.", folded.substring(0, 20))
    }

    @Test
    fun findsEveryMatchInAnyCase() {
        val hits = findIn(text, "quick", 3)
        assertEquals(2, hits.size)
        assertEquals(listOf(4, text.indexOf("QUICK")), hits.map { it.from })
        assertEquals("Quick", hits[0].match)
        assertEquals("QUICK", hits[1].match)
        assertTrue(hits.all { it.section == 3 && it.until - it.from == 5 })
    }

    @Test
    fun anAccentedLetterMatchesAPlainOneAndTheOtherWayRound() {
        assertEquals(1, findIn(text, "cafe", 0).size)
        assertEquals(1, findIn("a cafe", "CAFÉ", 0).size)
    }

    @Test
    fun wordsMatchAcrossAnyRunOfSpaceOrALineBreak() {
        val hits = findIn(text, "fox. jumped", 0)
        assertEquals(1, hits.size)
        assertEquals("fox. Jumped", hits[0].match)
        assertEquals(1, findIn("one  two three", "one two three", 0).size)
    }

    @Test
    fun theQueryIsTakenLiterally() {
        assertEquals(1, findIn("cost (5.00) total", "(5.00)", 0).size)
        assertEquals(0, findIn("cost 5x00 total", "5.00", 0).size)
        assertEquals(1, findIn("a+b", "a+b", 0).size)
    }

    @Test
    fun aShortOrBlankQueryFindsNothing() {
        assertTrue(findIn(text, "", 0).isEmpty())
        assertTrue(findIn(text, "  ", 0).isEmpty())
        assertTrue(findIn(text, "a", 0).isEmpty())
    }

    @Test
    fun theContextAroundAMatchHasNoLineBreaks() {
        val hit = findIn(text, "jumped", 0).single()
        assertEquals("The Quick brown fox. ", hit.before)
        assertTrue(!hit.after.contains('\n'))
    }

    @Test
    fun theListStopsAtTheLimit() {
        assertEquals(3, findIn("aa aa aa aa aa", "aa", 0, limit = 3).size)
    }

    private fun searchOver(vararg sections: String): BookSearch {
        val search = BookSearch(sections.size) { sections.getOrNull(it) }
        runBlocking { search.search("aa") }
        return search
    }

    private val thousand = "aa ".repeat(1000)

    @Test
    fun exactlyTheLimitOfMatchesIsNotCapped() {
        val search = searchOver(thousand, thousand, "nothing here")
        assertEquals(2000, search.hits.size)
        assertFalse(search.capped)
    }

    @Test
    fun oneMatchBeyondTheLimitIsCapped() {
        val search = searchOver(thousand, thousand, "one aa more")
        assertEquals(2000, search.hits.size)
        assertTrue(search.capped)
    }

    @Test
    fun aSectionWithMoreThanFitsIsCappedAndCutAtTheLimit() {
        val search = searchOver(thousand, thousand + "aa")
        assertEquals(2000, search.hits.size)
        assertTrue(search.capped)
        assertFalse(searchOver(thousand, thousand).capped)
    }

    @Test
    fun chineseAndJapaneseAreMatchedAsTheyAre() {
        val hits = findIn("吾輩は猫である。名前はまだ無い。", "名前", 1)
        assertEquals(listOf(8), hits.map { it.from })
    }
}
