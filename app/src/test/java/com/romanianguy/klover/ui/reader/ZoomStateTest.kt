package com.romanianguy.klover.ui.reader

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoomStateTest {
    private fun zoomedIn() = ZoomState().apply {
        scale = 2.5f
        offset = Offset(40f, -25f)
    }

    @Test
    fun aPageTakesOverTheZoomAndPositionOfTheOneBeforeIt() {
        val next = ZoomState()
        next.copyFrom(zoomedIn())
        assertTrue(next.isZoomed)
        assertEquals(2.5f, next.scale, 0f)
        assertEquals(Offset(40f, -25f), next.offset)
    }

    @Test
    fun aPageNotZoomedLeavesTheNextOneNotZoomed() {
        val next = zoomedIn()
        next.copyFrom(ZoomState())
        assertFalse(next.isZoomed)
        assertEquals(Offset.Zero, next.offset)
    }
}
