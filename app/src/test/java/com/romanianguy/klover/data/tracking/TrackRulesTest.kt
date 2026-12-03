package com.romanianguy.klover.data.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class TrackRulesTest {
    private val today = FuzzyDate(2026, 12, 3)
    private val ongoing = TrackMedia(1, "Blue Box")
    private val finished = TrackMedia(2, "Short One", chapters = 10, volumes = 3)

    private fun entry(status: TrackStatus?, progress: Int = 0, volumes: Int = 0) = TrackEntry(5, status, progress, volumes, 0)

    @Test
    fun kavitaNumbersBecomeWholeChaptersAndVolumes() {
        assertEquals(ReadPoint(null, 12), readPoint("-100000", "12"))
        assertEquals(ReadPoint(3, null), readPoint("3", "-100000"))
        assertEquals(ReadPoint(2, 10), readPoint("2", "10.5"))
        assertFalse(readPoint("0", "0").usable)
        assertFalse(readPoint(null, "").usable)
    }

    @Test
    fun twoPointsBecomeTheFurthestOfEach() {
        assertEquals(ReadPoint(4, 12), ReadPoint(4, 9).furthest(ReadPoint(null, 12)))
    }

    @Test
    fun theFirstChapterAddsTheSeriesAsReadingWithAStartDate() {
        val change = changeFor(null, ongoing, ReadPoint(chapter = 1), today)!!
        assertEquals(TrackStatus.Reading, change.status)
        assertEquals(1, change.progress)
        assertEquals(today, change.startedAt)
        assertNull(change.completedAt)
    }

    @Test
    fun progressNeverGoesBack() {
        assertNull(changeFor(entry(TrackStatus.Reading, progress = 8), ongoing, ReadPoint(chapter = 5), today))
        assertNull(changeFor(entry(TrackStatus.Reading, progress = 8), ongoing, ReadPoint(chapter = 8), today))
    }

    @Test
    fun aSeriesAlreadyBeingReadKeepsItsStatusAndStartDate() {
        val change = changeFor(entry(TrackStatus.Reading, progress = 8), ongoing, ReadPoint(chapter = 9), today)!!
        assertNull(change.status)
        assertNull(change.startedAt)
        assertEquals(9, change.progress)
    }

    @Test
    fun readingMovesAPlannedSeriesToReadingAndStartsIt() {
        val change = changeFor(entry(TrackStatus.Planning), ongoing, ReadPoint(chapter = 1), today)!!
        assertEquals(TrackStatus.Reading, change.status)
        assertEquals(today, change.startedAt)
    }

    @Test
    fun readingMovesAPausedOrDroppedSeriesBackWithoutANewStartDate() {
        for (status in listOf(TrackStatus.Paused, TrackStatus.Dropped)) {
            val change = changeFor(entry(status, progress = 4), ongoing, ReadPoint(chapter = 5), today)!!
            assertEquals(TrackStatus.Reading, change.status)
            assertNull(change.startedAt)
        }
    }

    @Test
    fun aSeriesBeingReReadStaysThat() {
        val change = changeFor(entry(TrackStatus.Repeating, progress = 3), ongoing, ReadPoint(chapter = 4), today)!!
        assertNull(change.status)
    }

    @Test
    fun theLastChapterOfAFinishedSeriesCompletesIt() {
        val change = changeFor(entry(TrackStatus.Reading, progress = 9), finished, ReadPoint(chapter = 10), today)!!
        assertEquals(TrackStatus.Completed, change.status)
        assertEquals(today, change.completedAt)
    }

    @Test
    fun aCompletedSeriesIsNotCompletedAgain() {
        assertNull(changeFor(entry(TrackStatus.Completed, progress = 10), finished, ReadPoint(chapter = 10), today))
    }

    @Test
    fun aCompletedSeriesThatGrowsGoesBackToReading() {
        val change = changeFor(entry(TrackStatus.Completed, progress = 100), ongoing, ReadPoint(chapter = 101), today)!!
        assertEquals(TrackStatus.Reading, change.status)
    }

    @Test
    fun aSeriesOfVolumesMovesTheVolumeCount() {
        val change = changeFor(entry(TrackStatus.Reading, volumes = 1), finished, ReadPoint(volume = 2), today)!!
        assertEquals(2, change.progressVolumes)
        assertNull(change.progress)
        assertNull(change.status)
    }

    @Test
    fun theLastVolumeOfAFinishedSeriesCompletesIt() {
        val change = changeFor(entry(TrackStatus.Reading, volumes = 2), finished, ReadPoint(volume = 3), today)!!
        assertEquals(TrackStatus.Completed, change.status)
    }

    @Test
    fun aChapterInsideAVolumeDoesNotFinishTheVolume() {
        val change = changeFor(null, finished, ReadPoint(volume = 3, chapter = 7), today)!!
        assertEquals(7, change.progress)
        assertNull(change.progressVolumes)
        assertEquals(TrackStatus.Reading, change.status)
    }

    @Test
    fun onlyASingleExactTitleLinksBySelf() {
        val a = TrackMedia(1, "Blue Box", synonyms = listOf("Ao no Hako"))
        val b = TrackMedia(2, "Blue Box (Novel)")
        assertEquals(a, exactMatch(listOf("blue-box"), listOf(a, b)))
        assertEquals(a, exactMatch(listOf("Ao no Hako"), listOf(b, a)))
        assertNull(exactMatch(listOf("Blue"), listOf(a, b)))
        assertNull(exactMatch(listOf("Blue Box"), listOf(a, TrackMedia(3, "BLUE BOX"))))
        assertNull(exactMatch(emptyList(), listOf(a)))
        assertEquals(a, exactMatch(listOf("Blue Box"), listOf(a, a)))
    }
}
