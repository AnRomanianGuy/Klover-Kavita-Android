package com.romanianguy.klover.data.events

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class SeasonalEventsTest {
    private fun on(year: Int, month: Int, day: Int) = SeasonalEvents.active(LocalDate.of(year, month, day))

    @Test
    fun halloweenStartsAWeekBeforeTheDay() {
        assertNull("the day before the window", on(2026, 10, 23))
        assertEquals(SeasonalEvent.Halloween, on(2026, 10, 24)?.event)
    }

    @Test
    fun itRunsThroughTheDayAndStaysForAWeek() {
        assertEquals(SeasonalEvent.Halloween, on(2026, 10, 31)?.event)
        assertEquals(SeasonalEvent.Halloween, on(2026, 11, 7)?.event)
        assertNull("the day after the week", on(2026, 11, 8))
    }

    @Test
    fun theRestOfTheYearHasNoEvent() {
        for ((m, d) in listOf(1 to 9, 2 to 20, 3 to 9, 3 to 25, 6 to 21, 9 to 30, 11 to 8, 12 to 10)) assertNull("$m/$d", on(2026, m, d))
    }

    @Test
    fun theSameEventAYearLaterIsANewOne() {
        val a = on(2026, 10, 25)!!
        val b = on(2027, 10, 25)!!
        assertEquals("halloween-2026", a.id)
        assertEquals("halloween-2027", b.id)
        assertNotEquals(a.id, b.id)
    }

    @Test
    fun leapYearsDoNotMoveIt() {
        assertEquals(SeasonalEvent.Halloween, on(2028, 10, 24)?.event)
        assertNull(on(2028, 10, 23))
    }

    @Test
    fun theDaysToTheDayCountDownAndGoNegative() {
        assertEquals(7, on(2026, 10, 24)!!.daysToPeak(LocalDate.of(2026, 10, 24)))
        assertEquals(0, on(2026, 10, 31)!!.daysToPeak(LocalDate.of(2026, 10, 31)))
        assertEquals(-7, on(2026, 11, 7)!!.daysToPeak(LocalDate.of(2026, 11, 7)))
    }

    @Test
    fun stPatricksDayStartsAWeekBeforeAndStaysAWeekAfter() {
        assertNull("the day before the window", on(2026, 3, 9))
        assertEquals(SeasonalEvent.StPatricks, on(2026, 3, 10)?.event)
        assertEquals(SeasonalEvent.StPatricks, on(2026, 3, 17)?.event)
        assertEquals(SeasonalEvent.StPatricks, on(2026, 3, 24)?.event)
        assertNull("the day after the week", on(2026, 3, 25))
        assertEquals("st-patricks-2026", on(2026, 3, 10)?.id)
    }

    @Test
    fun leapYearsDoNotMoveStPatricksDay() {
        assertEquals(SeasonalEvent.StPatricks, on(2028, 3, 10)?.event)
        assertNull(on(2028, 3, 9))
    }

    @Test
    fun christmasStartsTwoWeeksBeforeTheDayAndEndsWithIt() {
        assertNull("the day before the window", on(2026, 12, 10))
        assertEquals(SeasonalEvent.Christmas, on(2026, 12, 11)?.event)
        assertEquals(SeasonalEvent.Christmas, on(2026, 12, 24)?.event)
        assertEquals(SeasonalEvent.Christmas, on(2026, 12, 25)?.event)
    }

    @Test
    fun theDayAfterChristmasTheNewYearJoinsIn() {
        assertEquals(SeasonalEvent.ChristmasNewYear, on(2026, 12, 26)?.event)
        assertEquals(SeasonalEvent.ChristmasNewYear, on(2026, 12, 31)?.event)
        assertEquals(SeasonalEvent.ChristmasNewYear, on(2027, 1, 1)?.event)
    }

    @Test
    fun theMixLastsAWeekAfterNewYearsDay() {
        assertEquals(SeasonalEvent.ChristmasNewYear, on(2027, 1, 8)?.event)
        assertNull("the day after the week", on(2027, 1, 9))
    }

    @Test
    fun theWholeWinterIsOneSeasonForAProfile() {
        val christmas = on(2026, 12, 20)!!
        val mixed = on(2027, 1, 3)!!
        assertEquals("christmas-2026", christmas.id)
        assertEquals("a choice made at Christmas holds after it", christmas.id, mixed.id)
        assertNotEquals("the next winter is a new one", christmas.id, on(2027, 12, 20)!!.id)
    }

    @Test
    fun theDaysToTheDayCountToChristmasAndThenToNewYear() {
        assertEquals(14, on(2026, 12, 11)!!.daysToPeak(LocalDate.of(2026, 12, 11)))
        assertEquals(0, on(2026, 12, 25)!!.daysToPeak(LocalDate.of(2026, 12, 25)))
        assertEquals(6, on(2026, 12, 26)!!.daysToPeak(LocalDate.of(2026, 12, 26)))
        assertEquals(-7, on(2027, 1, 8)!!.daysToPeak(LocalDate.of(2027, 1, 8)))
    }

    @Test
    fun theWinterHasNoGapAndNoOverlap() {
        var day = LocalDate.of(2026, 12, 11)
        var previous = SeasonalEvent.Christmas
        while (!day.isAfter(LocalDate.of(2027, 1, 8))) {
            val event = on(day.year, day.monthValue, day.dayOfMonth)?.event
            assertEquals("a day is missing: $day", true, event != null)
            if (event != previous) assertEquals("order at $day", SeasonalEvent.ChristmasNewYear, event)
            previous = event!!
            day = day.plusDays(1)
        }
    }

    @Test
    fun everyDayOfTheYearHasAtMostOneEventAndTheCountIsRight() {
        var halloween = 0
        var patricks = 0
        var christmas = 0
        var mixed = 0
        var day = LocalDate.of(2026, 1, 1)
        while (day.year == 2026) {
            when (SeasonalEvents.active(day)?.event) {
                SeasonalEvent.Halloween -> halloween++
                SeasonalEvent.StPatricks -> patricks++
                SeasonalEvent.Christmas -> christmas++
                SeasonalEvent.ChristmasNewYear -> mixed++
                null -> Unit
            }
            day = day.plusDays(1)
        }
        assertEquals(SeasonalEvents.SHORT_LEAD_DAYS + SeasonalEvents.TAIL_DAYS + 1, halloween.toLong())
        assertEquals("Dec 11 to Dec 25", 15, christmas)
        assertEquals("Mar 10 to Mar 24", SeasonalEvents.SHORT_LEAD_DAYS + SeasonalEvents.TAIL_DAYS + 1, patricks.toLong())
        // Jan 1 to 8 of this year's start from the last winter, Dec 26 to 31 are this winter's
        assertEquals(8 + 6, mixed)
    }
}
