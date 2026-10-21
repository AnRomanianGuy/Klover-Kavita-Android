package com.romanianguy.klover.data.garden

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class YearRecapNoticeTest {
    @Test
    fun theSeasonRunsFromDecember20ThroughJanuary() {
        assertFalse(recapSeason(LocalDate.of(2026, 12, 19)))
        assertTrue(recapSeason(LocalDate.of(2026, 12, 20)))
        assertTrue(recapSeason(LocalDate.of(2026, 12, 31)))
        assertTrue(recapSeason(LocalDate.of(2027, 1, 1)))
        assertTrue(recapSeason(LocalDate.of(2027, 1, 31)))
        assertFalse(recapSeason(LocalDate.of(2027, 2, 1)))
        assertFalse(recapSeason(LocalDate.of(2026, 10, 21)))
    }

    @Test
    fun aNoticeNobodyHasSeenYetIsOpen() {
        assertTrue(noticeOpen(null, 1_000L))
    }

    @Test
    fun aNoticeStaysForADayFromTheFirstSight() {
        assertTrue(noticeOpen(1_000L, 1_000L + NOTICE_MS - 1))
        assertFalse(noticeOpen(1_000L, 1_000L + NOTICE_MS))
    }
}
