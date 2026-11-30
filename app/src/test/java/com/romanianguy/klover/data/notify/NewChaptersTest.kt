package com.romanianguy.klover.data.notify

import com.romanianguy.klover.data.model.ChapterDto
import com.romanianguy.klover.data.model.SeriesDetailDto
import com.romanianguy.klover.data.model.SeriesDto
import com.romanianguy.klover.data.model.VolumeDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewChaptersTest {
    private val before = SeenSeries(pages = 100, added = "2026-10-20T10:00:00Z")

    @Test
    fun a_series_not_seen_before_is_not_news() {
        assertFalse(hasNewChapter(null, SeenSeries(pages = 40, added = "2026-10-29T10:00:00Z")))
    }

    @Test
    fun more_pages_are_news() {
        assertTrue(hasNewChapter(before, before.copy(pages = 112)))
    }

    @Test
    fun a_newer_chapter_date_is_news_even_when_the_pages_match() {
        assertTrue(hasNewChapter(before, before.copy(added = "2026-10-28T08:30:00Z")))
    }

    @Test
    fun nothing_changed_is_not_news() {
        assertFalse(hasNewChapter(before, before))
    }

    @Test
    fun fewer_pages_after_a_rescan_are_not_news() {
        assertFalse(hasNewChapter(before, before.copy(pages = 90)))
    }

    @Test
    fun a_server_without_dates_falls_back_on_pages() {
        val noDates = SeenSeries(pages = 50, added = "")
        assertFalse(hasNewChapter(noDates, noDates))
        assertTrue(hasNewChapter(noDates, noDates.copy(pages = 62)))
    }

    @Test
    fun the_utc_date_is_preferred_to_the_local_one() {
        val series = SeriesDto(
            id = 4,
            pages = 10,
            lastChapterAdded = "2026-10-29T12:00:00",
            lastChapterAddedUtc = "2026-10-29T10:00:00Z",
        )
        assertEquals(SeenSeries(10, "2026-10-29T10:00:00Z"), series.seen())
        assertEquals(SeenSeries(10, "2026-10-29T12:00:00"), series.copy(lastChapterAddedUtc = null).seen())
        assertEquals(SeenSeries(10, ""), SeriesDto(id = 4, pages = 10).seen())
    }

    private fun chapter(number: String, order: Float, read: Int = 0, special: Boolean = false) =
        ChapterDto(id = order.toInt(), number = number, sortOrder = order, pages = 20, pagesRead = read, isSpecial = special)

    @Test
    fun theNoticeNamesTheNewestChapterThatWasNotStarted() {
        val detail = SeriesDetailDto(chapters = listOf(chapter("44", 44f, read = 20), chapter("45", 45f)))
        val named = newestUnread(detail)!!
        assertEquals(false, named.volume)
        assertEquals("45", named.value)
    }

    @Test
    fun whenTheNewestIsAlreadyStartedNothingIsNamed() {
        assertNull(newestUnread(SeriesDetailDto(chapters = listOf(chapter("44", 44f), chapter("45", 45f, read = 3)))))
    }

    @Test
    fun aVolumeIsNamedWhenItsChapterHasNoNumber() {
        val volume = VolumeDto(id = 9, number = 7, chapters = listOf(chapter("-100000", 7f)))
        val named = newestUnread(SeriesDetailDto(volumes = listOf(VolumeDto(id = 8, number = 6, chapters = listOf(chapter("-100000", 6f))), volume)))!!
        assertEquals(true, named.volume)
        assertEquals("7", named.value)
    }

    @Test
    fun chapterZeroInAVolumeIsNotNamedAsChapterZero() {
        val volume = VolumeDto(id = 9, number = 7, chapters = listOf(chapter("0", 7f)))
        val named = newestUnread(SeriesDetailDto(volumes = listOf(volume)))!!
        assertEquals(true, named.volume)
        assertEquals("7", named.value)
        assertNull(newestUnread(SeriesDetailDto(chapters = listOf(chapter("0", 1f)))))
    }

    @Test
    fun specialsAndEmptySeriesAreNotNamed() {
        assertNull(newestUnread(SeriesDetailDto(specials = listOf(chapter("1", 1f, special = true)))))
        assertNull(newestUnread(SeriesDetailDto(chapters = listOf(chapter("3", 3f, special = true)))))
        assertNull(newestUnread(SeriesDetailDto()))
    }
}
