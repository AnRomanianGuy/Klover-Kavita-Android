package com.romanianguy.klover.data.stats

import com.romanianguy.klover.data.model.FileDimensionDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StripUnitsTest {
    private fun piece(w: Int, h: Int, n: Int) = FileDimensionDto(width = w, height = h, pageNumber = n)

    @Test
    fun aPieceOfTheUsualLengthIsOneUnit() {
        val aspects = stripAspects(List(5) { piece(800, 1800, it) })
        assertEquals(5f, stripUnits(aspects, 0, 5), 0.001f)
    }

    @Test
    fun aLongerPieceCountsForMoreAndAShorterForLess() {
        val aspects = stripAspects(listOf(piece(800, 3600, 0), piece(800, 900, 1)))
        assertEquals(2f, stripUnits(aspects, 0, 1), 0.001f)
        assertEquals(0.5f, stripUnits(aspects, 1, 2), 0.001f)
    }

    @Test
    fun aPieceWithoutASizeCountsAsOne() {
        assertEquals(3f, stripUnits(emptyMap(), 0, 3), 0.001f)
        val aspects = stripAspects(listOf(piece(0, 1000, 0), piece(800, 0, 1), piece(-1, -1, 2)))
        assertEquals(3f, stripUnits(aspects, 0, 3), 0.001f)
        assertEquals(1f, stripUnits(stripAspects(null), 4, 5), 0.001f)
    }

    @Test
    fun anAbsurdSizeIsHeldToALimit() {
        val aspects = stripAspects(listOf(piece(10, 100_000, 0), piece(100_000, 10, 1)))
        assertEquals(20f / USUAL_STRIP_ASPECT, stripUnits(aspects, 0, 1), 0.001f)
        assertEquals(0.3f / USUAL_STRIP_ASPECT, stripUnits(aspects, 1, 2), 0.001f)
    }

    @Test
    fun anEmptyRangeIsNothing() {
        assertEquals(0f, stripUnits(emptyMap(), 3, 3), 0f)
        assertEquals(0f, stripUnits(emptyMap(), 5, 2), 0f)
    }

    @Test
    fun whatIsLearnedOnShortPiecesPredictsLongOnesToo() {
        // a reader who scrolls a usual-length piece in 9 s, met on a series sliced short (aspect 1, 0.44 units each)
        val shortAspects = stripAspects(List(40) { piece(800, 800, it) })
        var sample: PaceSample? = null
        for (page in 0 until 40) sample = addPace(PaceKind.Strips, sample, 9f * stripUnits(shortAspects, page, page + 1), stripUnits(shortAspects, page, page + 1))
        val perUnit = secondsPerUnit(PaceKind.Strips, sample)
        assertEquals(9f, perUnit, 0.3f)

        // then a series sliced long (aspect 4.5, two units each): ten pieces take 180 s
        val longAspects = stripAspects(List(10) { piece(800, 3600, it) })
        val byLength = secondsLeft(stripUnits(longAspects, 0, 10), perUnit)
        assertEquals(180f, byLength.toFloat(), 6f)

        // counted per piece, the same pace would have said a quarter of that
        val perPiece = 10 * 9f * 0.444f
        assertTrue("per piece would say $perPiece", perPiece < 0.3f * byLength)
    }
}
