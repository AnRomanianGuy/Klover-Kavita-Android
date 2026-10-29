package com.romanianguy.klover.data.notify

import com.romanianguy.klover.data.model.SeriesDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
