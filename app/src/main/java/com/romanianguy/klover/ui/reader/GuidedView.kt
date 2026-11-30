package com.romanianguy.klover.ui.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import kotlin.math.min

// how much of the screen a panel fills, so its frame is not cut by the edge
private const val PANEL_FILL = 0.94f

private const val MOST_ZOOM = 5f

// a panel that fills nearly the whole page is better left at the page's own size
private const val LEAST_ZOOM = 1.08f

internal class PanelView(val scale: Float, val offset: Offset)

// the zoom that puts [panel] (shares of a page [aspect] wide over high, shown to fit inside [box]) in the middle of the box,
// as large as the box allows
internal fun panelView(panel: Rect, aspect: Float, box: Size): PanelView {
    if (box.width <= 0f || box.height <= 0f || aspect <= 0f) return PanelView(1f, Offset.Zero)
    val pageW = if (box.width / box.height > aspect) box.height * aspect else box.width
    val pageH = pageW / aspect
    val left = (box.width - pageW) / 2f
    val top = (box.height - pageH) / 2f
    val panelW = panel.width * pageW
    val panelH = panel.height * pageH
    if (panelW <= 0f || panelH <= 0f) return PanelView(1f, Offset.Zero)
    val scale = (min(box.width / panelW, box.height / panelH) * PANEL_FILL).coerceIn(1f, MOST_ZOOM)
    if (scale < LEAST_ZOOM) return PanelView(1f, Offset.Zero)
    val centerX = left + panel.center.x * pageW
    val centerY = top + panel.center.y * pageH
    return PanelView(scale, Offset((box.width / 2f - centerX) * scale, (box.height / 2f - centerY) * scale))
}

private const val NONE = -1

// the panels of one page and the one on screen
@Stable
class GuidedPage {
    var found by mutableStateOf<PagePanels?>(null)
    var current by mutableIntStateOf(NONE)
        private set

    val entered: Boolean get() = current != NONE

    // the pager resets the zoom when the page leaves; this only forgets which panel was on
    fun leave() {
        current = NONE
    }

    suspend fun show(zoom: ZoomState, index: Int) {
        val page = found ?: return
        val panel = page.panels.getOrNull(index) ?: return
        current = index
        val view = panelView(panel, page.aspect, Size(zoom.size.width.toFloat(), zoom.size.height.toFloat()))
        zoom.region = null
        zoom.animateTo(view.scale, zoom.clamp(view.offset, view.scale))
    }

    // the next panel (or the one before) when this page has one in that direction
    suspend fun step(zoom: ZoomState, delta: Int): Boolean {
        val page = found ?: return false
        val next = when {
            current == NONE -> if (delta > 0) 0 else return false
            else -> current + delta
        }
        if (next !in page.panels.indices) return false
        show(zoom, next)
        return true
    }
}

// what the pager and the keys share: whether panels are on, the page on screen, and where a page turned from should land
@Stable
class GuidedController {
    var enabled by mutableStateOf(false)

    private var page: GuidedPage? = null
    private var zoom: ZoomState? = null
    private var arrivalPage = NONE
    private var arriveAtEnd = false

    fun attach(page: GuidedPage, zoom: ZoomState) {
        this.page = page
        this.zoom = zoom
    }

    // true when the page on screen moved to another panel; false when it has none that way and the page should turn
    suspend fun step(delta: Int): Boolean {
        if (!enabled) return false
        val page = page ?: return false
        val zoom = zoom ?: return false
        return page.step(zoom, delta)
    }

    // a step to the next panel or, with none left, [turn] to the page at [target] (which then opens on its last panel when
    // going back)
    suspend fun move(delta: Int, target: Int, turn: suspend () -> Unit) {
        if (step(delta)) return
        arrivalPage = target
        arriveAtEnd = delta < 0
        turn()
    }

    // whether [index] is a page that was turned back to, so it opens on its last panel
    fun opensAtEnd(index: Int): Boolean {
        val atEnd = arriveAtEnd && arrivalPage == index
        if (arrivalPage == index) {
            arrivalPage = NONE
            arriveAtEnd = false
        }
        return atEnd
    }
}

// a frame and the reading-order number on each panel found, drawn over the page where it lies in the box
@Composable
internal fun PanelOutlines(found: PagePanels?) {
    if (found == null) return
    val measurer = rememberTextMeasurer()
    Canvas(Modifier.fillMaxSize()) {
        val pageW = if (size.width / size.height > found.aspect) size.height * found.aspect else size.width
        val pageH = pageW / found.aspect
        val left = (size.width - pageW) / 2f
        val top = (size.height - pageH) / 2f
        for ((i, panel) in found.panels.withIndex()) {
            val origin = Offset(left + panel.left * pageW, top + panel.top * pageH)
            val extent = Size(panel.width * pageW, panel.height * pageH)
            drawRect(Color(0xFFFF2D55), origin, extent, style = Stroke(width = 4f))
            drawRect(Color(0xFFFF2D55), origin, Size(64f, 56f))
            drawText(measurer, (i + 1).toString(), origin + Offset(12f, 4f), TextStyle(color = Color.White, fontSize = 28.sp))
        }
    }
}
