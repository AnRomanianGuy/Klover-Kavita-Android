package com.romanianguy.klover.data.garden

import com.romanianguy.klover.data.history.HistoryEntry
import com.romanianguy.klover.data.stats.DayStat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.Month
import java.time.ZoneOffset

class YearRecapTest {
    private val zone = ZoneOffset.UTC

    private fun day(date: String, seconds: Long, pages: Int = 0, chapters: Int = 0) = date to DayStat(seconds, pages, chapters)

    private fun entry(id: Int, date: String, series: String, leaves: Int = 3, read: Boolean = true) = HistoryEntry(
        chapterId = id,
        seriesId = 1,
        seriesName = series,
        title = "Chapter $id",
        at = LocalDate.parse(date).atTime(12, 0).toInstant(zone).toEpochMilli(),
        leaves = leaves,
        read = read,
    )

    private fun recap(days: Map<String, DayStat>, history: List<HistoryEntry> = emptyList(), year: Int = 2026) =
        yearRecapOf(days, history, year, zone)

    @Test
    fun onlyTheAskedYearCounts() {
        val days = mapOf(
            day("2025-12-31", 3600, pages = 10, chapters = 1),
            day("2026-01-01", 1800, pages = 20, chapters = 2),
            day("2026-06-10", 600, pages = 5),
        )
        val r = recap(days)
        assertEquals(2400L, r.seconds)
        assertEquals(25, r.pages)
        assertEquals(2, r.chapters)
        assertEquals(2, r.activeDays)
    }

    @Test
    fun aDayUnderAMinuteIsNotAnActiveDay() {
        val r = recap(mapOf(day("2026-03-01", 30, pages = 1), day("2026-03-02", 90)))
        assertEquals(1, r.activeDays)
    }

    @Test
    fun theLongestStreakStopsAtTheEndOfTheYear() {
        val days = mapOf(
            day("2025-12-30", 600), day("2025-12-31", 600),
            day("2026-01-01", 600), day("2026-01-02", 600),
            day("2026-05-01", 600), day("2026-05-02", 600), day("2026-05-03", 600),
        )
        assertEquals(3, recap(days).longestStreak)
        assertEquals(2, recap(days, year = 2025).longestStreak)
    }

    @Test
    fun theBusiestMonthHasTheMostTime() {
        val days = mapOf(day("2026-02-03", 600), day("2026-02-04", 600), day("2026-07-01", 1000))
        assertEquals(Month.FEBRUARY, recap(days).busiestMonth)
        assertEquals(1000L, recap(days).bestDaySeconds)
    }

    @Test
    fun withoutAnyTimeThereIsNoBusiestMonth() {
        assertNull(recap(mapOf(day("2026-02-03", 0, pages = 3))).busiestMonth)
    }

    @Test
    fun topSeriesAreRankedByChaptersThenByName() {
        val history = listOf(
            entry(1, "2026-01-05", "Beta"), entry(2, "2026-01-06", "Beta"),
            entry(3, "2026-01-07", "Alpha"), entry(4, "2026-01-08", "Alpha"),
            entry(5, "2026-01-09", "Gamma"),
            entry(6, "2026-01-10", "Delta"),
            entry(7, "2026-01-11", ""),
        )
        val top = recap(mapOf(day("2026-01-05", 600)), history).topSeries
        assertEquals(listOf("Alpha" to 2, "Beta" to 2, "Delta" to 1), top.map { it.name to it.chapters })
    }

    @Test
    fun skimmedChaptersAndOtherYearsAreLeftOut() {
        val history = listOf(
            entry(1, "2026-02-01", "Kept"),
            entry(2, "2026-02-02", "Skimmed", read = false),
            entry(3, "2025-02-03", "Last year"),
        )
        val r = recap(mapOf(day("2026-02-01", 600)), history)
        assertEquals(listOf("Kept"), r.topSeries.map { it.name })
        assertEquals(1, r.clovers)
    }

    @Test
    fun cloversAreCountedByLeaves() {
        val history = listOf(
            entry(1, "2026-03-01", "A", leaves = 3),
            entry(2, "2026-03-02", "A", leaves = 4),
            entry(3, "2026-03-03", "A", leaves = 5),
            entry(4, "2026-03-04", "A", leaves = 4),
        )
        val r = recap(mapOf(day("2026-03-01", 600)), history)
        assertEquals(4, r.clovers)
        assertEquals(2, r.fourLeaf)
        assertEquals(1, r.fiveLeaf)
    }

    @Test
    fun chaptersComeFromTheDaysUnlessTheHistoryKnowsMore() {
        val history = listOf(entry(1, "2026-03-01", "A"), entry(2, "2026-03-02", "A"), entry(3, "2026-03-03", "A"))
        assertEquals(5, recap(mapOf(day("2026-03-01", 600, chapters = 5)), history).chapters)
        assertEquals(3, recap(mapOf(day("2026-03-01", 600, chapters = 1)), history).chapters)
    }

    @Test
    fun nothingReadMeansNoData() {
        assertFalse(recap(emptyMap()).hasData)
        assertTrue(recap(mapOf(day("2026-01-01", 0, pages = 1))).hasData)
    }

    @Test
    fun januaryOffersTheYearThatJustEnded() {
        val days = mapOf(day("2025-11-01", 600))
        assertEquals(2025, recapYear(days, LocalDate.of(2026, 1, 12)))
    }

    @Test
    fun januaryWithNothingFromLastYearOffersThisOne() {
        assertEquals(2026, recapYear(mapOf(day("2026-01-02", 600)), LocalDate.of(2026, 1, 12)))
    }

    @Test
    fun otherMonthsOfferTheCurrentYear() {
        val days = mapOf(day("2025-11-01", 600))
        assertEquals(2026, recapYear(days, LocalDate.of(2026, 2, 1)))
        assertEquals(2026, recapYear(days, LocalDate.of(2026, 12, 31)))
    }
}
