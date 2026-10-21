package com.romanianguy.klover.ui.events

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection

// where the screen's camera cut-out (punch hole or notch) is, in window pixels. Decor on the top edge stays away
// from it: a bulb or spider half behind the camera looks like a mistake
@Composable
internal fun rememberCutouts(): List<Rect> {
    val view = LocalView.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val top = WindowInsets.displayCutout.getTop(density)
    val left = WindowInsets.displayCutout.getLeft(density, LayoutDirection.Ltr)
    val right = WindowInsets.displayCutout.getRight(density, LayoutDirection.Ltr)
    return remember(top, left, right, configuration) {
        view.rootWindowInsets?.displayCutout?.boundingRects.orEmpty()
            .map { Rect(it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat()) }
    }
}

// whether [box] runs into a cut-out, with [margin] of air around it
internal fun List<Rect>.hit(box: Rect, margin: Float): Boolean = any { it.inflate(margin).overlaps(box) }

// stretches of the top edge between [x0] and [x1] that a camera hole leaves free, with some air round the hole.
// Wire is hung along each, ending beside the hole and starting again after it
internal fun freeRuns(cutouts: List<Rect>, x0: Float, x1: Float, ry: Float, unit: Float): List<Pair<Float, Float>> {
    val gaps = cutouts.filter { it.top < ry && it.bottom > 0f && it.right > x0 && it.left < x1 }.sortedBy { it.left }
    val runs = ArrayList<Pair<Float, Float>>()
    var from = x0
    for (gap in gaps) {
        val left = gap.left - 9 * unit
        if (left > from) runs += from to left
        from = maxOf(from, gap.right + 9 * unit)
    }
    if (from < x1) runs += from to x1
    return runs
}

// draws [block] with the cut-outs (plus air round them) left blank, for things that run across, like wire or a web
internal fun DrawScope.aroundCutouts(cutouts: List<Rect>, block: DrawScope.() -> Unit) {
    if (cutouts.isEmpty()) {
        block()
        return
    }
    val hole = Path().apply { for (c in cutouts) addOval(c.inflate(4f * density)) }
    clipPath(hole, ClipOp.Difference, block)
}
