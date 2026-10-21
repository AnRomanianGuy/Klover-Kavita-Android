package com.romanianguy.klover.ui.events

import androidx.compose.ui.geometry.Rect
import com.romanianguy.klover.data.events.SeasonalEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FreeRunsTest {
    private val unit = 2f
    private val band = 60f

    @Test
    fun withoutAHoleTheWholeSpanIsFree() {
        assertEquals(listOf(0f to 1000f), freeRuns(emptyList(), 0f, 1000f, band, unit))
    }

    @Test
    fun aHoleSplitsTheSpanAndLeavesAirAroundIt() {
        val hole = Rect(500f, 10f, 560f, 70f)
        // 9 units of air on each side
        assertEquals(listOf(0f to 482f, 578f to 1000f), freeRuns(listOf(hole), 0f, 1000f, band, unit))
    }

    @Test
    fun aHoleBelowTheBandIsNotInTheWay() {
        val low = Rect(500f, 120f, 560f, 180f)
        assertEquals(listOf(0f to 1000f), freeRuns(listOf(low), 0f, 1000f, band, unit))
    }

    @Test
    fun aHoleOutsideTheSpanIsNotInTheWay() {
        val other = Rect(1200f, 0f, 1260f, 50f)
        assertEquals(listOf(0f to 1000f), freeRuns(listOf(other), 0f, 1000f, band, unit))
    }

    @Test
    fun aHoleAtTheStartLeavesOnlyTheRunAfterIt() {
        val hole = Rect(0f, 0f, 40f, 40f)
        assertEquals(listOf(58f to 1000f), freeRuns(listOf(hole), 0f, 1000f, band, unit))
    }

    @Test
    fun twoHolesLeaveThreeRuns() {
        val a = Rect(200f, 0f, 240f, 40f)
        val b = Rect(700f, 0f, 740f, 40f)
        assertEquals(listOf(0f to 182f, 258f to 682f, 758f to 1000f), freeRuns(listOf(b, a), 0f, 1000f, band, unit))
    }

    @Test
    fun holesThatTouchMergeIntoOneGap() {
        val a = Rect(200f, 0f, 240f, 40f)
        val b = Rect(250f, 0f, 290f, 40f)
        assertEquals(listOf(0f to 182f, 308f to 1000f), freeRuns(listOf(a, b), 0f, 1000f, band, unit))
    }
}

class EventLookTest {
    private val looks = SeasonalEvent.entries.associateWith { it.look() }

    @Test
    fun everyEventHasALook() {
        assertEquals(SeasonalEvent.entries.size, looks.size)
    }

    @Test
    fun aRingStartsAndEndsOnTheSameColourSoTheSweepHasNoSeam() {
        for ((event, look) in looks) {
            assertTrue("$event needs a few colours", look.ring.size >= 3)
            assertEquals("$event ring", look.ring.first(), look.ring.last())
        }
    }

    @Test
    fun eachEventHasItsOwnName() {
        assertEquals(looks.size, looks.values.map { it.name }.toSet().size)
    }

    @Test
    fun theWinterEventsHaveDifferentRings() {
        assertNotEquals(looks.getValue(SeasonalEvent.Christmas).ring, looks.getValue(SeasonalEvent.ChristmasNewYear).ring)
    }
}
