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
