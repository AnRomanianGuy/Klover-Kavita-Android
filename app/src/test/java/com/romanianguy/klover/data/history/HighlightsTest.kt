package com.romanianguy.klover.data.history

import com.romanianguy.klover.data.session.SingleFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.file.Files

class HighlightsTest {
    private val speech = "It was a bright cold day in April, and the clocks were striking thirteen."

    private fun mark(from: Int, words: String) =
        BookHighlight(1L, 7, 2, "Series", "Title", 3, from, from + words.length, words, 0, "", 0L)

    private fun highlights() = Highlights(
        SingleFile(Files.createTempFile("highlights", ".json").toFile()),
        CoroutineScope(Job() + Dispatchers.Unconfined),
    )

    @Test
    fun aHighlightStaysWhereItWasMade() {
        val words = "bright cold day"
        val at = speech.indexOf(words)
        assertEquals(at until at + words.length, mark(at, words).anchoredIn(speech))
    }

    @Test
    fun aHighlightFollowsItsWordsWhenTheTextMovesAlong() {
        val words = "clocks were striking"
        val moved = "Added words at the start. $speech"
        val found = mark(speech.indexOf(words), words).anchoredIn(moved)
        assertEquals(moved.indexOf(words) until moved.indexOf(words) + words.length, found)
    }

    @Test
    fun aHighlightSurvivesAnotherEditionsSpacingAndQuotes() {
        val words = "She said “it’s a bright cold day” to him"
        val older = "Chapter one. $words, and walked on."
        val newer = "Chapter one. She  said \"it's a Bright cold day\" to him, and walked on."
        val found = mark(older.indexOf(words), words).anchoredIn(newer)!!
        assertEquals("She  said \"it's a Bright cold day\" to him", newer.substring(found.first, found.last + 1))
    }

    @Test
    fun aHighlightFollowsItsStartAndEndWhenAWordInTheMiddleChanged() {
        val words = "the clocks were striking thirteen and nobody in the street looked up at all"
        val older = "It was a bright cold day, $words. Then it rained."
        val newer = "It was a bright cold day, the clocks were striking thirteen and hardly anybody in the street looked up at all. Then it rained."
        val found = mark(older.indexOf(words), words).anchoredIn(newer)!!
        val shown = newer.substring(found.first, found.last + 1)
        assertEquals(true, shown.startsWith("the clocks were striking") && shown.endsWith("looked up at all"))
    }

    @Test
    fun aHighlightWhoseWordsAreGoneForGoodIsNotDrawn() {
        val words = "something that is not in this edition at all, with enough words to matter"
        assertNull(mark(5, words).anchoredIn(speech))
    }

    @Test
    fun ofTwoPlacesWithTheSameWordsTheNearerOneWins() {
        val twice = "the cat sat. the cat ran."
        val second = twice.lastIndexOf("the cat")
        assertEquals(second until second + 7, mark(second + 3, "the cat").anchoredIn(twice))
    }

    @Test
    fun aHighlightWhoseWordsAreGoneHasNoPlace() {
        assertNull(mark(4, "bright cold day").anchoredIn("A different section entirely."))
        assertNull(mark(0, "").anchoredIn(speech))
    }

    @Test
    fun aHighlightLongerThanWhatIsKeptStillFindsItsStart() {
        val long = "word ".repeat(300)
        val made = BookHighlight(1L, 7, 2, "S", "T", 0, 0, long.length, shortened(long), 0, "", 0L)
        assertEquals(0 until long.length, made.anchoredIn(long))
    }

    @Test
    fun aLongHighlightKeepsItsFullLengthAfterAnEditionChange() {
        val passage = (0 until 150).joinToString(" ") { "word$it" }
        val older = "Intro. $passage Outro."
        val newer = "Intro.  ${passage.replaceFirst("word0", "WORD0")} Outro."
        val made = BookHighlight(1L, 7, 2, "S", "T", 0, 7, 7 + passage.length, shortened(passage), 0, "", 0L)
        val start = newer.indexOf("WORD0")
        assertEquals(start until start + passage.length, made.anchoredIn(newer))
        assertEquals(7 until 7 + passage.length, made.anchoredIn(older))
    }

    @Test
    fun aRepeatedStartDoesNotHideTheRightPassage() {
        val words = "the ship left the harbour at dawn and sailed north along the coast for three days"
        val older = "Prologue. $words. The end."
        val decoy = "the ship left the harbour at dawn but then it turned back"
        val real = "the ship left the harbour at dawn and sailed far north along the coast for three days"
        val newer = "Prologue. $decoy. ${"filler ".repeat(50)}$real. The end."
        val found = mark(older.indexOf(words), words).anchoredIn(newer)!!
        assertEquals(newer.indexOf(real), found.first)
        assertEquals(true, newer.substring(found.first, found.last + 1).endsWith("for three days"))
    }

    @Test
    fun aShortPhraseIsNotPlacedOnAFarAwayLookAlike() {
        val words = "the quick fox"
        val far = "x".repeat(6000) + " The  Quick Fox jumps."
        assertNull(mark(0, words).anchoredIn(far))
        val near = "Start. " + "x".repeat(100) + " The  Quick Fox jumps."
        assertEquals(near.indexOf("The"), mark(0, words).anchoredIn(near)!!.first)
        assertNull(mark(0, "the cat").anchoredIn("THE CAT sat."))
    }

    @Test
    fun koreanSyllablesWithTheSameFirstSoundAreNotTheSamePlace() {
        val words = "한국어로 쓰인 오래된 책의 이야기"
        assertNull(mark(0, words).anchoredIn("하구어로 쓰이 오러데 책의 이야기"))
    }

    @Test
    fun voicedAndPlainKanaAreNotTheSamePlace() {
        val words = "がっこうへいきますそしてかえります"
        assertNull(mark(0, words).anchoredIn("かっこうへいきますそしてかえります"))
    }

    @Test
    fun accentsAndCapitalsStillMatchLoosely() {
        val words = "the café by the river was closed"
        val book = "The  CAFE by the river was closed"
        assertEquals(0 until book.length, mark(0, words).anchoredIn(book))
    }

    @Test
    fun colourNoteAndRemovalChangeOnlyThatHighlight() {
        val store = highlights()
        store.add(mark(0, "It was"))
        store.add(mark(10, "bright").copy(id = 2L))
        store.recolor(2L, 3)
        store.setNote(2L, "a note")
        assertEquals(listOf(0, 3), store.items.value.map { it.color })
        assertEquals("a note", store.items.value[1].note)
        store.remove(1L)
        assertEquals(listOf(2L), store.items.value.map { it.id })
    }

    @Test
    fun twoHighlightsMadeInTheSameMillisecondKeepTheirOwnIds() {
        val store = highlights()
        val first = store.add(mark(0, "It was"))
        val second = store.add(mark(10, "bright"))
        assertEquals(2, store.items.value.map { it.id }.toSet().size)
        assertEquals(first.id + 1, second.id)
        store.remove(second.id)
        assertEquals(listOf(first.id), store.items.value.map { it.id })
    }
}
