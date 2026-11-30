package com.romanianguy.klover.ui.reader

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// the panels of a page in reading order, as shares of the page, and the width over height of the page they are shares of
@Immutable
class PagePanels(val aspect: Float, val panels: List<Rect>)

// the narrowest bridge between two panels that still counts as a gap, as a share of the page side
private const val LEAST_GAP = 0.0065f

// a line with no more than this share of its length filled is empty enough to cut along
private const val EMPTY_SHARE = 0.012f

// a speech balloon over the gutter fills part of the line with paper-coloured pixels: a line that is mostly that, and at
// most this filled, can be cut along as well. Art is not cut through
private const val BRIDGE_SHARE = 0.65f
private const val BRIDGE_PAPER = 0.5f

// a thin dark line that fills this much of a piece, from side to side, is the shared frame of two panels that touch
private const val DIVIDER_SHARE = 0.97f
private const val DIVIDER_DARK = 0.3f
private const val MOST_DIVIDER = 0.015f
private const val DIVIDER_EDGE = 0.08f

// a piece smaller than this is a page number, a caption or a speck, not a panel
private const val LEAST_SIDE = 0.07f
private const val LEAST_AREA = 0.018f

// breathing room round each panel
private const val PANEL_PADDING = 0.008f

private const val MOST_PANELS = 24
private const val MOST_PIECES = 400
private const val MOST_DEPTH = 8

// panels that are read across a row when no line can be cut between them (slanted gutters, panels that overlap) are in the
// same row when this much of the shorter one lies beside the other
private const val SAME_ROW = 0.4f

// the boxes of the panels must cover this much of the page, or the page was not understood and is shown whole
private const val LEAST_COVER = 0.45f
private const val MOST_ONE_PANEL = 0.7f
private const val BIG_BOX = 0.45f
private const val DEBRIS = 0.2f

// the lines of a band round the page are nearly all ink, it is thin, and the first line past it is mostly paper
private const val BAND_INK = 0.85f
private const val LEAD_INK = 0.03f
private const val FRAME_INK = 0.97f
private const val MOST_BAND = 0.05f
private const val AFTER_BAND_PAPER = 0.5f

// a balloon: smaller than this share of the page, filling less than this of its box, and mostly paper-coloured; it joins a
// panel it comes within this of, and a box with this much of it inside another is part of that one
private const val BALLOON_SIZE = 0.12f
private const val BALLOON_FILL = 0.88f
private const val BALLOON_PAPER = 0.55f
private const val NEAR_BALLOON = 0.02f
private const val INSIDE = 0.6f

// a box is a panel when it is full of art (this much of it not paper-coloured) or has a frame line along this many sides; the
// frame is a dark line along at least this share of a side
private const val RICH_INK = 0.3f
private const val THIN = 0.15f
private const val FRAMED_SIDES = 2
private const val FRAME_DARK = 0.45f
private const val FRAME_SIDE = 0.4f
private const val FRAME_DEPTH = 4

// panels may share a little room (the boxes of slanted panels do), not much
private const val MOST_SHARED = 0.25f
private const val TIDY_OVERLAP = 0.004f
private const val INSIDE_BIGGER = 0.8f

// [luma] is the page as a [w] x [h] grid of tones. The gutters are the paper-coloured area that reaches the page edge, so
// they can run at any angle; every piece of the page left between them is a panel. A piece that two panels share through a
// thin bridge (a balloon over the gutter) is cut apart again. [rtl] reads a row from its right end, as manga does. Null
// when there are not two or more panels, as on a splash page or when the page was not understood: it is then shown whole
internal fun detectPanels(luma: FloatArray, w: Int, h: Int, rtl: Boolean): List<Rect>? {
    if (w < 16 || h < 16 || luma.size < w * h) return null
    // Paper is the brightest wide tone of a page, and it is the page edge on most pages. Art that runs to the edge makes the edge
    // a tone of the art, so the bright tone goes first; on a dark page it finds no gutter and the edge tone is used
    val edge = paperTone(luma, w, h)
    val tones = listOfNotNull(edge, brightPaper(luma)?.takeIf { abs(it - edge) > 0.05f }).sortedDescending()
    // Two readings of the page: by the frame lines round each panel, and by the paper-coloured gutters between them. Each knows
    // things the other does not (a balloon over a gutter hides the gutter but not the frame; a panel with no frame has only its
    // gutter), so the one that finds more panels is kept
    var byFrames: Found? = null
    for (paper in tones) {
        byFrames = accepted(
            framedPanels(luma, w, h, paper, rtl)
                ?.filter { it.width >= LEAST_SIDE && it.height >= LEAST_SIDE && it.width * it.height >= LEAST_AREA }.orEmpty(),
        ) { it }
        if (byFrames != null) break
    }
    var byGutters: Found? = null
    search@ for (dividers in booleanArrayOf(false, true)) {
        for (paper in tones) {
            byGutters = panelsOn(luma, w, h, paper, rtl, dividers)
            if (byGutters != null) break@search
        }
    }
    // a reading whose boxes lie on each other is a worse sign than one that cuts the page into pieces
    val chosen = when {
        byFrames == null -> byGutters
        byGutters == null -> byFrames
        byFrames.tidy != byGutters.tidy -> if (byFrames.tidy) byFrames else byGutters
        byFrames.panels.size > byGutters.panels.size -> byFrames
        else -> byGutters
    }
    return chosen?.panels
}

internal var panelTrace: ((String) -> Unit)? = null

private class Found(val panels: List<Rect>, val cover: Float, val tidy: Boolean = true)

// the brightest tone that a good share of the page has, or null on a page that has none
private fun brightPaper(luma: FloatArray): Float? {
    val bins = FloatArray(32)
    for (v in luma) bins[(v * 31.999f).toInt().coerceIn(0, 31)]++
    val need = luma.size * 0.012f
    for (i in 30 downTo 0) {
        val window = bins[i] + bins[i + 1] + (if (i > 0) bins[i - 1] else 0f)
        if (window >= need && bins[i] + bins[i + 1] >= need * 0.5f) {
            val tone = ((i + 0.5f) * bins[i] + (i + 1.5f) * bins[i + 1] + (i - 0.5f) * (if (i > 0) bins[i - 1] else 0f)) / window / 32f
            return tone.takeIf { it >= 0.55f }
        }
    }
    return null
}

// the page without a dark band or a printed frame round it: lines along each side that are nearly all ink, thin, and followed
// by paper. Art that runs to the edge has no paper behind its outer lines, so it is left whole
private class Inner(val left: Int, val top: Int, val right: Int, val bottom: Int)

private fun innerPage(luma: FloatArray, w: Int, h: Int, paper: Float): Inner {
    fun inkShare(line: Int, row: Boolean): Float {
        val n = if (row) w else h
        var ink = 0
        for (i in 0 until n) {
            val v = if (row) luma[line * w + i] else luma[i * w + line]
            if (abs(v - paper) > INK_DIFFERENCE) ink++
        }
        return ink.toFloat() / n
    }

    // how many lines to take off a side, and how many of them are paper outside the band
    fun band(from: Int, step: Int, lines: Int, row: Boolean): Pair<Int, Int> {
        val most = (lines * MOST_BAND).toInt()
        var lead = 0
        while (lead < most && inkShare(from + step * lead, row) <= LEAD_INK) lead++
        val least = if (lead > 0) FRAME_INK else BAND_INK
        var count = 0
        while (count < most && inkShare(from + step * (lead + count), row) >= least) count++
        if (count == 0 || count >= most) return 0 to 0
        // what follows must be paper, or this was the art and not a band round it
        if (inkShare(from + step * (lead + count), row) > 1f - AFTER_BAND_PAPER) return 0 to 0
        return lead to lead + count + 1
    }

    val sides = listOf(band(0, 1, w, false), band(0, 1, h, true), band(w - 1, -1, w, false), band(h - 1, -1, h, true))
    // a frame (paper outside the band) counts only when all four sides have one and each line is unbroken between the corners;
    // a row of panels has a frame of its own that is not
    val framed = sides.count { it.first > 0 }
    val usable = if (framed == 0) {
        sides
    } else if (framed == 4 && unbrokenFrame(luma, w, h, paper, sides.map { it.first })) {
        sides
    } else {
        sides.map { if (it.first > 0) 0 to 0 else it }
    }
    return Inner(usable[0].second, usable[1].second, w - usable[2].second, h - usable[3].second)
}

// the frame lines, [at] lines in from the left, top, right and bottom edges, are ink all the way between the corners
private fun unbrokenFrame(luma: FloatArray, w: Int, h: Int, paper: Float, at: List<Int>): Boolean {
    val left = at[0]
    val top = at[1]
    val right = w - 1 - at[2]
    val bottom = h - 1 - at[3]
    if (right - left < 8 || bottom - top < 8) return false
    fun ink(x: Int, y: Int) = abs(luma[y * w + x] - paper) > INK_DIFFERENCE
    var filled = 0
    var total = 0
    for (x in left..right) {
        total += 2
        if (ink(x, top)) filled++
        if (ink(x, bottom)) filled++
    }
    for (y in top..bottom) {
        total += 2
        if (ink(left, y)) filled++
        if (ink(right, y)) filled++
    }
    return filled >= total * FRAME_INK
}

private fun panelsOn(luma: FloatArray, w: Int, h: Int, paper: Float, rtl: Boolean, dividers: Boolean): Found? {
    val inner = innerPage(luma, w, h, paper)
    if (inner.left > 0 || inner.top > 0 || inner.right < w || inner.bottom < h) {
        val iw = inner.right - inner.left
        val ih = inner.bottom - inner.top
        if (iw < 16 || ih < 16) return null
        val cropped = FloatArray(iw * ih) { luma[(inner.top + it / iw) * w + inner.left + it % iw] }
        val found = panelsOn(cropped, iw, ih, paper, rtl, dividers) ?: return null
        // the panels are shares of the cropped page, so they become shares of the whole page
        val mapped = found.panels.map { r ->
            Rect(
                (inner.left + r.left * iw) / w, (inner.top + r.top * ih) / h,
                (inner.left + r.right * iw) / w, (inner.top + r.bottom * ih) / h,
            )
        }
        return Found(mapped, found.cover * iw * ih / (w * h))
    }
    val total = w * h
    val minGap = max(2, (min(w, h) * LEAST_GAP).toInt())
    val wide = thickPaper(luma, w, h, paper, minGap)
    val gutter = BooleanArray(total)
    val stack = IntArray(total)
    var top = 0
    fun reach(i: Int) {
        if (gutter[i] || !wide[i]) return
        gutter[i] = true
        stack[top++] = i
    }
    for (x in 0 until w) {
        reach(x)
        reach((h - 1) * w + x)
    }
    for (y in 0 until h) {
        reach(y * w)
        reach(y * w + w - 1)
    }
    while (top > 0) {
        val i = stack[--top]
        val x = i % w
        val y = i / w
        if (x > 0) reach(i - 1)
        if (x < w - 1) reach(i + 1)
        if (y > 0) reach(i - w)
        if (y < h - 1) reach(i + w)
    }

    // the pieces of page between the gutters
    val label = IntArray(total)
    val pieces = ArrayList<IntArray>() // left, top, right (inclusive), bottom (inclusive), area
    for (start in 0 until total) {
        if (gutter[start] || label[start] != 0) continue
        if (pieces.size >= MOST_PIECES) return null
        val id = pieces.size + 1
        var left = Int.MAX_VALUE
        var topY = Int.MAX_VALUE
        var right = -1
        var bottom = -1
        var area = 0
        label[start] = id
        stack[top++] = start
        while (top > 0) {
            val i = stack[--top]
            val x = i % w
            val y = i / w
            area++
            if (x < left) left = x
            if (x > right) right = x
            if (y < topY) topY = y
            if (y > bottom) bottom = y
            for (dy in -1..1) {
                val ny = y + dy
                if (ny < 0 || ny >= h) continue
                for (dx in -1..1) {
                    val nx = x + dx
                    if (nx < 0 || nx >= w) continue
                    val n = ny * w + nx
                    if (!gutter[n] && label[n] == 0) {
                        label[n] = id
                        stack[top++] = n
                    }
                }
            }
        }
        pieces += intArrayOf(left, topY, right, bottom, area)
    }

    val boxes = ArrayList<IntArray>()
    for ((index, p) in pieces.withIndex()) {
        if (p[4] < total * LEAST_AREA) continue
        splitPiece(luma, paper, dividers, label, w, h, index + 1, p[0], p[1], p[2] + 1, p[3] + 1, minGap, 0, boxes)
    }
    return accepted(
        withoutBalloons(boxes, w, h).filter { it.width >= LEAST_SIDE && it.height >= LEAST_SIDE && it.width * it.height >= LEAST_AREA },
    ) { inReadingOrder(it, rtl) }
}

// Panels that make sense as the panels of a page, in reading order and given their room, or null when they do not: too few or
// too many, one that is nearly the whole page (a picture, as on a chapter's title page), or too little of the page covered
private fun accepted(found: List<Rect>, inOrder: (List<Rect>) -> List<Rect>): Found? {
    // a box that lies inside a bigger one (a figure's head, a balloon) is part of that panel, not another
    val panels = found.filterIndexed { i, p ->
        val area = p.width * p.height
        found.indices.none { j ->
            j != i && found[j].width * found[j].height > area * 1.15f && intersection(p, found[j]) >= INSIDE_BIGGER * area
        }
    }
    if (panels.size !in 2..MOST_PANELS) return null
    val areas = panels.map { it.width * it.height }
    if (areas.max() > MOST_ONE_PANEL) return null
    // one big box with only small pieces beside it is a picture with something round it
    if (areas.max() >= BIG_BOX && areas.sum() - areas.max() < DEBRIS) return null
    // how much of the page the panels cover, with what two of them share counted once
    var shared = 0f
    for (i in panels.indices) for (j in i + 1 until panels.size) shared += intersection(panels[i], panels[j])
    val cover = areas.sum() - shared
    if (cover < LEAST_COVER || shared > MOST_SHARED * areas.sum()) return null
    // read in order on the panels as they are, then given their room
    val ordered = inOrder(panels).map { r ->
        Rect(
            max(0f, r.left - PANEL_PADDING), max(0f, r.top - PANEL_PADDING),
            min(1f, r.right + PANEL_PADDING), min(1f, r.bottom + PANEL_PADDING),
        )
    }
    return Found(ordered, cover, tidy = shared <= TIDY_OVERLAP * areas.sum())
}

// A speech balloon or a caption that lies over a gutter is a piece of its own: small, mostly paper-coloured, and rounded, so
// it does not fill its box. It is not a panel. It is added to the panel it touches (so its text is not cut off), and a box
// that lies inside a bigger one is part of that one
private fun withoutBalloons(boxes: List<IntArray>, w: Int, h: Int): List<Rect> {
    val total = w.toFloat() * h
    fun rect(b: IntArray) = Rect(b[0].toFloat() / w, b[1].toFloat() / h, (b[2] + 1f) / w, (b[3] + 1f) / h)
    val balloons = ArrayList<Rect>()
    val panels = ArrayList<Rect>()
    for (b in boxes) {
        val boxArea = (b[2] - b[0] + 1f) * (b[3] - b[1] + 1f)
        val rounded = b[4] / boxArea < BALLOON_FILL
        val paperShare = b[5].toFloat() / b[4]
        val ink = 1f - paperShare
        panelTrace?.invoke("box %.2f,%.2f,%.2f,%.2f ink %.2f fill %.2f framed sides %d".format(b[0].toFloat() / w, b[1].toFloat() / h, (b[2] + 1f) / w, (b[3] + 1f) / h, ink, b[4] / boxArea, b[6]))
        when {
            boxArea / total < BALLOON_SIZE && rounded && paperShare > BALLOON_PAPER -> balloons += rect(b)
            // a stretch of page the gutters happened to leave, with little in it and no frame: a strand of hair, an arm, blank
            // paper, not a panel
            ink < RICH_INK && b[6] < FRAMED_SIDES -> Unit
            // and so is a thin one without a frame, a strand of hair or an arm that reaches out of a panel
            b[6] < FRAMED_SIDES && minOf(b[2] - b[0] + 1, b[3] - b[1] + 1).toFloat() < THIN * min(w, h) -> Unit
            else -> panels += rect(b)
        }
    }
    for (balloon in balloons) {
        val host = panels.indices.maxByOrNull { intersection(panels[it], balloon.inflate(NEAR_BALLOON)) } ?: continue
        if (intersection(panels[host], balloon.inflate(NEAR_BALLOON)) > 0f) panels[host] = panels[host].union(balloon)
    }
    // a box that mostly lies inside a bigger one is part of it
    val keep = ArrayList<Rect>()
    for ((i, p) in panels.withIndex()) {
        val area = p.width * p.height
        val inside = panels.indices.any { j ->
            j != i && (panels[j].width * panels[j].height > area || (panels[j].width * panels[j].height == area && j < i)) &&
                intersection(p, panels[j]) >= INSIDE * area
        }
        if (!inside) keep += p
    }
    return keep
}

private fun Rect.inflate(by: Float) = Rect(left - by, top - by, right + by, bottom + by)

private fun Rect.union(o: Rect) = Rect(min(left, o.left), min(top, o.top), max(right, o.right), max(bottom, o.bottom))

// the paper-coloured pixels that are wide enough, across and down, to be gutter: a one-pixel white line through a panel is not
private fun thickPaper(luma: FloatArray, w: Int, h: Int, paper: Float, least: Int): BooleanArray {
    val total = w * h
    val near = BooleanArray(total) { abs(luma[it] - paper) <= INK_DIFFERENCE }
    val across = IntArray(total)
    for (y in 0 until h) {
        var x = 0
        while (x < w) {
            if (!near[y * w + x]) {
                x++
                continue
            }
            var end = x
            while (end < w && near[y * w + end]) end++
            for (i in x until end) across[y * w + i] = end - x
            x = end
        }
    }
    val wide = BooleanArray(total)
    for (x in 0 until w) {
        var y = 0
        while (y < h) {
            if (!near[y * w + x]) {
                y++
                continue
            }
            var end = y
            while (end < h && near[end * w + x]) end++
            val down = end - y
            for (i in y until end) wide[i * w + x] = min(down, across[i * w + x]) >= least
            y = end
        }
    }
    return wide
}

private fun intersection(a: Rect, b: Rect): Float {
    val iw = min(a.right, b.right) - max(a.left, b.left)
    val ih = min(a.bottom, b.bottom) - max(a.top, b.top)
    return if (iw > 0f && ih > 0f) iw * ih else 0f
}

// a piece cut where a thin bridge joins two panels; the boxes of what is left go to [out] as left, top, right, bottom
private fun splitPiece(
    luma: FloatArray,
    paper: Float,
    dividers: Boolean,
    label: IntArray,
    w: Int,
    h: Int,
    id: Int,
    x0: Int,
    y0: Int,
    x1: Int,
    y1: Int,
    minGap: Int,
    depth: Int,
    out: MutableList<IntArray>,
) {
    if (depth < MOST_DEPTH) {
        for (byRows in booleanArrayOf(true, false)) {
            val lines = if (byRows) y1 - y0 else x1 - x0
            val across = if (byRows) x1 - x0 else y1 - y0
            val filled = IntArray(lines)
            val white = IntArray(lines)
            for (y in y0 until y1) for (x in x0 until x1) {
                if (label[y * w + x] != id) continue
                val line = if (byRows) y - y0 else x - x0
                filled[line]++
                if (abs(luma[y * w + x] - paper) <= INK_DIFFERENCE) white[line]++
            }
            val empty = max(1, (across * EMPTY_SHARE).toInt())
            val bridge = (across * BRIDGE_SHARE).toInt()
            val runs = ArrayList<IntRange>()
            var start = -1
            var last = -1
            for (i in 0 until lines) {
                if (filled[i] <= empty || (filled[i] <= bridge && white[i] >= filled[i] * BRIDGE_PAPER)) continue
                if (start >= 0 && i - last - 1 >= minGap) {
                    runs += start..last
                    start = i
                } else if (start < 0) {
                    start = i
                }
                last = i
            }
            if (start >= 0) runs += start..last
            if (runs.size < 2) continue
            for (run in runs) {
                val a = (if (byRows) y0 else x0) + run.first
                val b = (if (byRows) y0 else x0) + run.last + 1
                if (byRows) splitPiece(luma, paper, dividers, label, w, h, id, x0, a, x1, b, minGap, depth + 1, out)
                else splitPiece(luma, paper, dividers, label, w, h, id, a, y0, b, y1, minGap, depth + 1, out)
            }
            return
        }
        // no gap: a dark line all the way across, thin and not at the piece's edge, divides two panels that touch
        for (byRows in if (dividers) booleanArrayOf(true, false) else booleanArrayOf()) {
            val lines = if (byRows) y1 - y0 else x1 - x0
            val across = if (byRows) x1 - x0 else y1 - y0
            val dark = IntArray(lines)
            for (y in y0 until y1) for (x in x0 until x1) {
                if (label[y * w + x] == id && luma[y * w + x] <= DIVIDER_DARK) dark[if (byRows) y - y0 else x - x0]++
            }
            val thickest = max(3, ((if (byRows) h else w) * MOST_DIVIDER).toInt())
            var i = (lines * DIVIDER_EDGE).toInt()
            val stop = lines - (lines * DIVIDER_EDGE).toInt()
            while (i < stop) {
                if (dark[i] < across * DIVIDER_SHARE) {
                    i++
                    continue
                }
                var end = i
                while (end < lines && dark[end] >= across * DIVIDER_SHARE) end++
                if (end - i in 2..thickest && end <= stop) {
                    val a = (if (byRows) y0 else x0) + i
                    val b = (if (byRows) y0 else x0) + end
                    if (byRows) {
                        splitPiece(luma, paper, dividers, label, w, h, id, x0, y0, x1, a, minGap, depth + 1, out)
                        splitPiece(luma, paper, dividers, label, w, h, id, x0, b, x1, y1, minGap, depth + 1, out)
                    } else {
                        splitPiece(luma, paper, dividers, label, w, h, id, x0, y0, a, y1, minGap, depth + 1, out)
                        splitPiece(luma, paper, dividers, label, w, h, id, b, y0, x1, y1, minGap, depth + 1, out)
                    }
                    return
                }
                i = end
            }
        }
    }
    // the box of what the piece has in this range, and how much of it there is and how much of that is paper-coloured
    var left = Int.MAX_VALUE
    var top = Int.MAX_VALUE
    var right = -1
    var bottom = -1
    var area = 0
    var white = 0
    for (y in y0 until y1) for (x in x0 until x1) {
        if (label[y * w + x] != id) continue
        if (x < left) left = x
        if (x > right) right = x
        if (y < top) top = y
        if (y > bottom) bottom = y
        area++
        if (abs(luma[y * w + x] - paper) <= INK_DIFFERENCE) white++
    }
    if (right < 0) return
    // how many of the four sides of the box run along a dark line: a panel's own frame. The line may lie a pixel or two in from
    // the edge of the box, which the blur of a scan leaves a soft halo round
    fun dark(x: Int, y: Int) = label[y * w + x] == id && luma[y * w + x] <= FRAME_DARK
    fun along(count: Int, length: Int, at: (Int, Int) -> Boolean): Boolean {
        var hits = 0
        for (i in 0 until length) if ((0 until FRAME_DEPTH).any { at(i, it) }) hits++
        return hits >= length * FRAME_SIDE && count >= 0
    }
    var framed = 0
    val width = right - left + 1
    val height = bottom - top + 1
    if (along(0, width) { i, d -> dark(left + i, min(bottom, top + d)) }) framed++
    if (along(0, width) { i, d -> dark(left + i, max(top, bottom - d)) }) framed++
    if (along(0, height) { i, d -> dark(min(right, left + d), top + i) }) framed++
    if (along(0, height) { i, d -> dark(max(left, right - d), top + i) }) framed++
    out += intArrayOf(left, top, right, bottom, area, white, framed)
}

// A page is laid out by cutting it with lines that cross no panel: cut across the page first and the top part is read
// first; cut down the page and the left part is read first, the right part first for manga. Where no line can be cut (slanted
// gutters, panels that overlap), the panels that share a row are read across it
internal fun inReadingOrder(panels: List<Rect>, rtl: Boolean): List<Rect> {
    if (panels.size < 2) return panels
    for (byRows in booleanArrayOf(true, false)) {
        val parts = cutAcross(panels, byRows) ?: continue
        val (first, second) = if (!byRows && rtl) parts.second to parts.first else parts
        return inReadingOrder(first, rtl) + inReadingOrder(second, rtl)
    }
    val sorted = panels.sortedBy { it.top }
    val rows = ArrayList<MutableList<Rect>>()
    for (panel in sorted) {
        val row = rows.firstOrNull { r ->
            val head = r.first()
            val shared = min(head.bottom, panel.bottom) - max(head.top, panel.top)
            shared >= SAME_ROW * min(head.height, panel.height)
        }
        if (row != null) row += panel else rows += mutableListOf(panel)
    }
    return rows.flatMap { row -> if (rtl) row.sortedByDescending { it.center.x } else row.sortedBy { it.center.x } }
}

// the panels on each side of a line that crosses none of them, or null when there is no such line
private fun cutAcross(panels: List<Rect>, byRows: Boolean): Pair<List<Rect>, List<Rect>>? {
    val sorted = panels.sortedBy { if (byRows) it.top else it.left }
    var reach = if (byRows) sorted[0].bottom else sorted[0].right
    for (i in 1 until sorted.size) {
        val start = if (byRows) sorted[i].top else sorted[i].left
        if (start >= reach) return sorted.subList(0, i) to sorted.subList(i, sorted.size)
        reach = max(reach, if (byRows) sorted[i].bottom else sorted[i].right)
    }
    return null
}
