package com.romanianguy.klover.data.history

import com.romanianguy.klover.data.session.SingleFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.file.Files

class BookPlacesTest {
    private fun places() = BookPlaces(
        SingleFile(Files.createTempFile("places", ".json").toFile()),
        CoroutineScope(Job() + Dispatchers.Unconfined),
    )

    @Test
    fun aChapterComesBackToTheScreenItWasLeftOn() {
        val places = places()
        places.set(chapterId = 9, section = 1, fraction = 0.4f)
        assertEquals(0.4f, places.fraction(9, 1), 0f)
    }

    @Test
    fun aPlaceInAnotherSectionDoesNotApply() {
        val places = places()
        places.set(9, section = 1, fraction = 0.4f)
        assertEquals(0f, places.fraction(9, 2), 0f)
        assertEquals(0f, places.fraction(10, 1), 0f)
    }

    @Test
    fun theLatestPlaceReplacesTheOldOneAndOtherChaptersStay() {
        val places = places()
        places.set(9, 1, 0.4f)
        places.set(5, 3, 0.9f)
        places.set(9, 2, 0.1f)
        assertEquals(0f, places.fraction(9, 1), 0f)
        assertEquals(0.1f, places.fraction(9, 2), 0f)
        assertEquals(0.9f, places.fraction(5, 3), 0f)
    }

    @Test
    fun theOldestPlacesAreDroppedPastTheLimit() {
        var list = emptyList<BookPlace>()
        repeat(250) { list = placed(list, BookPlace(it, 0, 0.5f)) }
        assertEquals(200, list.size)
        assertEquals(50, list.first().chapterId)
        assertEquals(249, list.last().chapterId)
    }

    @Test
    fun theTextPositionComesBackOnlyForItsSection() {
        val places = places()
        places.set(chapterId = 9, section = 2, fraction = 0.5f, speech = 4200)
        assertEquals(4200, places.speech(9, 2))
        assertEquals(-1, places.speech(9, 3))
        assertEquals(-1, places.speech(8, 2))
    }

    @Test
    fun aPlaceSavedBeforeThePositionExistedReadsAsUnknown() {
        val places = places()
        places.set(chapterId = 9, section = 1, fraction = 0.4f)
        assertEquals(-1, places.speech(9, 1))
    }

    @Test
    fun theSentPlaceStaysWhileTheSectionDoesAndGoesWhenItChanges() {
        val places = places()
        places.set(9, section = 2, fraction = 0.1f)
        places.markPushed(9, 2, "//BODY/DIV[1]/P[3]")
        places.set(9, section = 2, fraction = 0.5f)
        assertEquals("//BODY/DIV[1]/P[3]", places.pushed(9, 2))
        places.set(9, section = 3, fraction = 0f)
        assertEquals("", places.pushed(9, 3))
        assertEquals("", places.pushed(9, 2))
    }

    @Test
    fun noSentPlaceIsEmpty() {
        val places = places()
        places.set(9, section = 1, fraction = 0.4f)
        assertEquals("", places.pushed(9, 1))
        assertEquals("", places.pushed(10, 1))
        places.markPushed(10, 1, "x")
        assertEquals("", places.pushed(10, 1))
    }
}
