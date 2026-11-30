package com.romanianguy.klover.ui.reader

import androidx.compose.ui.geometry.Rect
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

// A made-up comic page and where its panels really are, in the order they are read. [truth] is empty for a page that is
// one picture (a splash page), which should be shown whole
internal class MangaPage(
    val kind: String,
    val luma: FloatArray,
    val w: Int,
    val h: Int,
    val truth: List<Rect>,
    val rtl: Boolean,
)

internal val PAGE_KINDS = listOf(
    "grid", "stagger", "diagonal", "bleed", "noisy", "framed", "splash", "spread", "crowded", "tone",
    "scanband", "pageframe", "skew", "balloons", "touching",
)

private class Canvas(val w: Int, val h: Int, paper: Float) {
    val px = FloatArray(w * h) { paper }

    fun rect(x0: Int, y0: Int, x1: Int, y1: Int, tone: Float) {
        for (y in max(0, y0) until min(h, y1)) for (x in max(0, x0) until min(w, x1)) px[y * w + x] = tone
    }

    fun frame(x0: Int, y0: Int, x1: Int, y1: Int, thick: Int, tone: Float) {
        rect(x0, y0, x1, y0 + thick, tone)
        rect(x0, y1 - thick, x1, y1, tone)
        rect(x0, y0, x0 + thick, y1, tone)
        rect(x1 - thick, y0, x1, y1, tone)
    }

    // only where the page still has [onto], so a shape never spills out of the panel it belongs to
    fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, tone: Float, onto: Float? = null) {
        for (y in max(0, (cy - ry).toInt()) until min(h, (cy + ry).toInt() + 1)) {
            for (x in max(0, (cx - rx).toInt()) until min(w, (cx + rx).toInt() + 1)) {
                val dx = (x - cx) / rx
                val dy = (y - cy) / ry
                if (dx * dx + dy * dy <= 1f && (onto == null || px[y * w + x] == onto)) px[y * w + x] = tone
            }
        }
    }

    // a filled four-sided shape, by scan lines
    fun quad(xs: FloatArray, ys: FloatArray, tone: Float) {
        for (y in max(0, ys.min().toInt()) until min(h, ys.max().toInt() + 1)) {
            val cuts = ArrayList<Float>()
            for (i in 0 until 4) {
                val j = (i + 1) % 4
                val ya = ys[i]
                val yb = ys[j]
                if ((y + 0.5f >= min(ya, yb)) && (y + 0.5f < max(ya, yb)) && ya != yb) {
                    cuts += xs[i] + (xs[j] - xs[i]) * (y + 0.5f - ya) / (yb - ya)
                }
            }
            cuts.sort()
            var i = 0
            while (i + 1 < cuts.size) {
                for (x in max(0, cuts[i].toInt()) until min(w, cuts[i + 1].toInt() + 1)) px[y * w + x] = tone
                i += 2
            }
        }
    }
}

private fun Canvas.art(x0: Int, y0: Int, x1: Int, y1: Int, rnd: Random, tone: Boolean = false) {
    val base = if (tone) 0.55f else 0.3f + rnd.nextFloat() * 0.4f
    rect(x0, y0, x1, y1, base)
    shade(x0, y0, x1, y1, rnd, base, tone)
}

// figures and shading inside a shape that is already filled with [base]: dark and light blobs of different sizes
private fun Canvas.shade(x0: Int, y0: Int, x1: Int, y1: Int, rnd: Random, base: Float, tone: Boolean) {
    repeat(4 + rnd.nextInt(6)) {
        val cx = x0 + rnd.nextFloat() * (x1 - x0)
        val cy = y0 + rnd.nextFloat() * (y1 - y0)
        val r = (x1 - x0) * (0.06f + rnd.nextFloat() * 0.2f)
        ellipse(cx, cy, r, r * (0.6f + rnd.nextFloat()), if (rnd.nextBoolean()) 0.1f else 0.85f, onto = base)
    }
    if (tone) {
        // screentone: a fine dot pattern that is mid grey from far
        for (y in max(0, y0) until min(h, y1)) for (x in max(0, x0) until min(w, x1)) {
            if ((x + y) % 3 == 0 && px[y * w + x] == base) px[y * w + x] = 0.25f
        }
    }
}

// the framed panel as it looks on the page
private fun Canvas.panel(x0: Int, y0: Int, x1: Int, y1: Int, rnd: Random, frame: Boolean = true, tone: Boolean = false) {
    art(x0, y0, x1, y1, rnd, tone)
    if (frame) frame(x0, y0, x1, y1, 2, 0.05f)
}

private fun Rect.share(w: Int, h: Int) = Rect(left / w, top / h, right / w, bottom / h)

// shares of 1 that add up to 1, none smaller than [least]
private fun split(n: Int, least: Float, rnd: Random): List<Float> {
    while (true) {
        val raw = List(n) { 0.5f + rnd.nextFloat() }
        val sum = raw.sum()
        val parts = raw.map { it / sum }
        if (parts.all { it >= least }) return parts
    }
}

private fun noisy(c: Canvas, rnd: Random, sigma: Float) {
    for (i in c.px.indices) c.px[i] = (c.px[i] + (rnd.nextFloat() - 0.5f) * 2f * sigma * 1.7f).coerceIn(0f, 1f)
    // a little blur, like a scan
    val copy = c.px.copyOf()
    for (y in 1 until c.h - 1) for (x in 1 until c.w - 1) {
        var s = 0f
        for (dy in -1..1) for (dx in -1..1) s += copy[(y + dy) * c.w + x + dx]
        c.px[y * c.w + x] = (copy[y * c.w + x] * 0.5f + s / 9f * 0.5f)
    }
}

// pages that are made from rows of panels, or from columns of them
internal fun mangaPage(kind: String, seed: Int): MangaPage {
    val rnd = Random(seed * 7919 + kind.hashCode())
    val wide = kind == "spread"
    val w = if (wide) 640 else 440
    val h = if (wide) 460 else 640
    val rtl = rnd.nextInt(3) != 0 || wide
    val paper = if (kind == "noisy" || kind == "tone") 0.78f + rnd.nextFloat() * 0.14f else 1f
    val c = Canvas(w, h, paper)
    val truth = ArrayList<Rect>()
    val margin = if (kind == "bleed") 0f else 0.025f + rnd.nextFloat() * 0.035f
    val gutter = 0.014f + rnd.nextFloat() * 0.02f
    val frame = kind != "bleed" || rnd.nextBoolean()
    val x0 = (margin * w).toInt()
    val y0 = (margin * h).toInt()
    val x1 = w - x0
    val y1 = h - y0
    val gx = if (kind == "touching") 0 else max(3, (gutter * w).toInt())
    val gy = if (kind == "touching") 0 else max(3, (gutter * h).toInt())
    val spots = ArrayList<Pair<Float, Float>>() // where two panels meet, for balloons to sit over
    val tone = kind == "tone"

    fun cell(l: Int, t: Int, r: Int, b: Int) {
        c.panel(l, t, r, b, rnd, frame = frame || kind == "framed", tone = tone && rnd.nextBoolean())
        truth += Rect(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat()).share(w, h)
    }

    when (kind) {
        "splash" -> {
            c.panel(x0, y0, x1, y1, rnd)
        }

        "stagger" -> {
            // columns of different heights; a layout that a line could cut across the whole page is read by rows and is not
            // what this is for, so another is drawn
            var columnsOfCells: List<List<Rect>>
            do {
                val columns = 2 + rnd.nextInt(2)
                val widths = split(columns, 0.26f, rnd)
                var cursor = x0
                val made = ArrayList<List<Rect>>()
                for ((ci, share) in widths.withIndex()) {
                    val colW = ((x1 - x0 - gx * (columns - 1)) * share).toInt()
                    val cl = cursor
                    val cr = if (ci == columns - 1) x1 else cl + colW
                    val cells = if (ci == 0) 1 + rnd.nextInt(2) else 2 + rnd.nextInt(2)
                    val heights = split(cells, 0.22f, rnd)
                    var yy = y0
                    val mine = ArrayList<Rect>()
                    for ((i, hs) in heights.withIndex()) {
                        val ch = ((y1 - y0 - gy * (cells - 1)) * hs).toInt()
                        val top = yy
                        val bottom = if (i == cells - 1) y1 else top + ch
                        mine += Rect(cl.toFloat(), top.toFloat(), cr.toFloat(), bottom.toFloat())
                        yy = bottom + gy
                    }
                    made += mine
                    cursor = cr + gx
                }
                columnsOfCells = made
            } while (rowsAlign(columnsOfCells))
            for (column in columnsOfCells) for (b in column) c.panel(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt(), rnd, frame)
            // columns are read from the right in manga, and from the left otherwise; each from the top down
            val shares = columnsOfCells.map { column -> column.map { it.share(w, h) } }
            (if (rtl) shares.reversed() else shares).forEach { truth += it }
        }

        "diagonal" -> {
            val rows = 2 + rnd.nextInt(2)
            val heights = split(rows, 0.2f, rnd)
            var yy = y0
            for ((ri, hs) in heights.withIndex()) {
                val top = yy
                val bottom = if (ri == rows - 1) y1 else top + ((y1 - y0 - gy * (rows - 1)) * hs).toInt()
                val mid = x0 + ((x1 - x0) * (0.35f + rnd.nextFloat() * 0.3f)).toInt()
                val slant = ((x1 - x0) * (0.03f + rnd.nextFloat() * 0.05f)).toInt() * (if (rnd.nextBoolean()) 1 else -1)
                val left = floatArrayOf(x0.toFloat(), (mid + slant).toFloat(), (mid - slant).toFloat(), x0.toFloat())
                val right = floatArrayOf((mid + slant + gx).toFloat(), x1.toFloat(), x1.toFloat(), (mid - slant + gx).toFloat())
                val ys = floatArrayOf(top.toFloat(), top.toFloat(), bottom.toFloat(), bottom.toFloat())
                for (poly in listOf(left, right)) {
                    val base = 0.3f + rnd.nextFloat() * 0.4f
                    c.quad(poly, ys, base)
                    c.shade(poly.min().toInt(), top, poly.max().toInt(), bottom, rnd, base, tone = false)
                }
                val lb = Rect(x0.toFloat(), top.toFloat(), max(mid + slant, mid - slant).toFloat(), bottom.toFloat())
                val rb = Rect(min(mid + slant, mid - slant).toFloat() + gx, top.toFloat(), x1.toFloat(), bottom.toFloat())
                val pair = listOf(lb.share(w, h), rb.share(w, h))
                (if (rtl) pair.reversed() else pair).forEach { truth += it }
                yy = bottom + gy
            }
        }

        "crowded" -> {
            // many small panels, narrow gutters
            val rows = 4 + rnd.nextInt(2)
            val heights = split(rows, 0.12f, rnd)
            var yy = y0
            for ((ri, hs) in heights.withIndex()) {
                val top = yy
                val bottom = if (ri == rows - 1) y1 else top + ((y1 - y0 - gy * (rows - 1)) * hs).toInt()
                val cols = 1 + rnd.nextInt(3)
                val widths = split(cols, 0.2f, rnd)
                var xx = x0
                val rowCells = ArrayList<Rect>()
                for ((ci, ws) in widths.withIndex()) {
                    val l = xx
                    val r = if (ci == cols - 1) x1 else l + ((x1 - x0 - gx * (cols - 1)) * ws).toInt()
                    c.panel(l, top, r, bottom, rnd, frame)
                    rowCells += Rect(l.toFloat(), top.toFloat(), r.toFloat(), bottom.toFloat()).share(w, h)
                    xx = r + gx
                }
                (if (rtl) rowCells.reversed() else rowCells).forEach { truth += it }
                yy = bottom + gy
            }
        }

        else -> {
            val rows = if (wide) 1 + rnd.nextInt(2) else 2 + rnd.nextInt(3)
            val heights = split(rows, 0.16f, rnd)
            var yy = y0
            for ((ri, hs) in heights.withIndex()) {
                val top = yy
                val bottom = if (ri == rows - 1) y1 else top + ((y1 - y0 - gy * (rows - 1)) * hs).toInt()
                val cols = if (wide) 2 + rnd.nextInt(3) else 1 + rnd.nextInt(3)
                val widths = split(cols, 0.22f, rnd)
                var xx = x0
                val rowCells = ArrayList<Rect>()
                for ((ci, ws) in widths.withIndex()) {
                    val l = xx
                    val r = if (ci == cols - 1) x1 else l + ((x1 - x0 - gx * (cols - 1)) * ws).toInt()
                    if (kind == "framed" && rnd.nextBoolean()) {
                        // a white panel: only its frame, a few figures and a balloon
                        c.rect(l, top, r, bottom, 1f)
                        c.frame(l, top, r, bottom, 2, 0.05f)
                        c.ellipse((l + r) / 2f, (top + bottom) / 2f, (r - l) * 0.12f, (bottom - top) * 0.2f, 0.15f, onto = 1f)
                        c.ellipse((l + r) / 2f + (r - l) * 0.25f, top + (bottom - top) * 0.3f, (r - l) * 0.14f, (bottom - top) * 0.12f, 0.9f, onto = 1f)
                    } else {
                        c.panel(l, top, r, bottom, rnd, frame || kind == "framed", tone = tone && rnd.nextBoolean())
                    }
                    rowCells += Rect(l.toFloat(), top.toFloat(), r.toFloat(), bottom.toFloat()).share(w, h)
                    if (ci < cols - 1) spots += (r + gx / 2f) to ((top + bottom) / 2f)
                    xx = r + gx
                }
                (if (rtl) rowCells.reversed() else rowCells).forEach { truth += it }
                if (ri < rows - 1) spots += (w / 2f) to (bottom + gy / 2f)
                yy = bottom + gy
            }
        }
    }
    if (kind == "balloons") {
        // speech balloons that sit across the gutter between two panels
        for (spot in spots.shuffled(rnd).take(2 + rnd.nextInt(3))) {
            val rx = w * (0.05f + rnd.nextFloat() * 0.03f)
            val ry = h * (0.03f + rnd.nextFloat() * 0.02f)
            c.ellipse(spot.first, spot.second, rx + 2, ry + 2, 0.05f)
            c.ellipse(spot.first, spot.second, rx, ry, 1f)
        }
    }
    if (kind == "pageframe") c.frame((w * 0.012f).toInt(), (h * 0.012f).toInt(), w - (w * 0.012f).toInt(), h - (h * 0.012f).toInt(), 3, 0.05f)
    if (kind == "scanband") {
        // the dark strip a scanner leaves where the page ends, on some sides
        val band = 0.012f + rnd.nextFloat() * 0.02f
        val tone = 0.08f + rnd.nextFloat() * 0.2f
        if (rnd.nextBoolean()) c.rect(0, 0, w, (band * h).toInt(), tone)
        if (rnd.nextBoolean()) c.rect(0, h - (band * h).toInt(), w, h, tone)
        c.rect(0, 0, (band * w).toInt(), h, tone)
        if (rnd.nextBoolean()) c.rect(w - (band * w).toInt(), 0, w, h, tone)
    }
    if (kind == "noisy" || kind == "tone") noisy(c, rnd, 0.02f + rnd.nextFloat() * 0.025f)
    if (kind == "skew") {
        val turn = (0.5f + rnd.nextFloat() * 1.5f) * (if (rnd.nextBoolean()) 1f else -1f) * 0.01745f
        val rotated = turned(c.px, w, h, turn, paper)
        val boxes = truth.map { r ->
            val corners = listOf(r.left to r.top, r.right to r.top, r.left to r.bottom, r.right to r.bottom).map { (fx, fy) ->
                val dx = fx * w - w / 2f
                val dy = fy * h - h / 2f
                val cs = kotlin.math.cos(turn)
                val sn = kotlin.math.sin(turn)
                (dx * cs - dy * sn + w / 2f) / w to (dx * sn + dy * cs + h / 2f) / h
            }
            Rect(corners.minOf { it.first }, corners.minOf { it.second }, corners.maxOf { it.first }, corners.maxOf { it.second })
        }
        return MangaPage(kind, rotated, w, h, boxes, rtl)
    }
    return MangaPage(kind, c.px, w, h, if (kind == "splash") emptyList() else truth, rtl)
}

// the page turned by [angle] about its middle, the new corners paper
private fun turned(px: FloatArray, w: Int, h: Int, angle: Float, paper: Float): FloatArray {
    val cs = kotlin.math.cos(angle)
    val sn = kotlin.math.sin(angle)
    val out = FloatArray(w * h) { paper }
    for (y in 0 until h) for (x in 0 until w) {
        val dx = x - w / 2f
        val dy = y - h / 2f
        val sx = dx * cs + dy * sn + w / 2f
        val sy = -dx * sn + dy * cs + h / 2f
        val ix = sx.toInt()
        val iy = sy.toInt()
        if (ix in 0 until w && iy in 0 until h) out[y * w + x] = px[iy * w + ix]
    }
    return out
}

// whether two or more columns side by side have a line across all of them that crosses no panel, which makes them read by rows
private fun rowsAlign(columns: List<List<Rect>>): Boolean {
    for (from in columns.indices) for (to in from + 1 until columns.size) {
        if (cutsAcross(columns.subList(from, to + 1).flatten())) return true
    }
    return false
}

private fun cutsAcross(boxes: List<Rect>): Boolean {
    val sorted = boxes.sortedBy { it.top }
    var reach = sorted[0].bottom
    for (i in 1 until sorted.size) {
        if (sorted[i].top >= reach) return true
        reach = max(reach, sorted[i].bottom)
    }
    return false
}

internal fun overlap(a: Rect, b: Rect): Float {
    val w = min(a.right, b.right) - max(a.left, b.left)
    val h = min(a.bottom, b.bottom) - max(a.top, b.top)
    if (w <= 0f || h <= 0f) return 0f
    val inter = w * h
    return inter / (a.width * a.height + b.width * b.height - inter)
}
