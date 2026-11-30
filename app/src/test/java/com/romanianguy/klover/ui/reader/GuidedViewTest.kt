package com.romanianguy.klover.ui.reader

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuidedViewTest {
    // a phone held upright, and a page a little wider than it
    private val box = Size(1000f, 2000f)

    @Test
    fun aPanelInTheMiddleOfThePageIsCentredAndMagnified() {
        val view = panelView(Rect(0.25f, 0.25f, 0.75f, 0.5f), aspect = 0.5f, box = box)
        // the page fills the box, so the panel is 500 wide and 500 high and its width sets the zoom
        assertEquals(1000f / 500f * 0.94f, view.scale, 0.001f)
        // the centre of the panel is the centre of the box, so no shift is left over
        assertEquals(0f, view.offset.x, 0.5f)
        assertEquals((1000f - 750f) * view.scale, view.offset.y, 0.5f)
    }

    @Test
    fun aPanelHighUpMovesThePageDown() {
        val view = panelView(Rect(0.1f, 0f, 0.9f, 0.25f), aspect = 0.5f, box = box)
        assertTrue("the page is shifted down: ${view.offset.y}", view.offset.y > 0f)
    }

    @Test
    fun aPanelAsWideAsThePageHasNothingToZoomInto() {
        val view = panelView(Rect(0f, 0f, 1f, 0.25f), aspect = 0.5f, box = box)
        assertEquals(1f, view.scale, 0f)
    }

    @Test
    fun aPanelOnTheLeftMovesThePageToTheRight() {
        val view = panelView(Rect(0f, 0.4f, 0.4f, 0.6f), aspect = 0.5f, box = box)
        assertTrue("the page is shifted right: ${view.offset.x}", view.offset.x > 0f)
    }

    @Test
    fun aPanelThatFillsThePageLeavesItAtItsOwnSize() {
        val view = panelView(Rect(0.01f, 0.01f, 0.99f, 0.99f), aspect = 0.5f, box = box)
        assertEquals(1f, view.scale, 0f)
        assertEquals(Offset.Zero, view.offset)
    }

    @Test
    fun aTinyPanelDoesNotZoomPastTheLimit() {
        val view = panelView(Rect(0.45f, 0.45f, 0.5f, 0.5f), aspect = 0.5f, box = box)
        assertEquals(5f, view.scale, 0f)
    }

    @Test
    fun aWidePageInATallBoxLeavesRoomAboveAndBelowItAndTheMathKnowsIt() {
        // the page is 1000 wide and 500 high in the middle of the 2000 high box, so the panel at its top edge sits 500 down
        val view = panelView(Rect(0f, 0f, 0.5f, 0.5f), aspect = 2f, box = box)
        val panelCentreY = 750f + 125f
        assertEquals((1000f - panelCentreY) * view.scale, view.offset.y, 0.5f)
    }

    @Test
    fun anUnmeasuredBoxOrPageGivesNoZoom() {
        assertEquals(1f, panelView(Rect(0f, 0f, 0.5f, 0.5f), 0.5f, Size.Zero).scale, 0f)
        assertEquals(1f, panelView(Rect(0f, 0f, 0.5f, 0.5f), 0f, box).scale, 0f)
        assertEquals(1f, panelView(Rect(0.5f, 0.5f, 0.5f, 0.5f), 0.5f, box).scale, 0f)
    }
}
