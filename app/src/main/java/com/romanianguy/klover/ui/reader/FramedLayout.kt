package com.romanianguy.klover.ui.reader

import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// A line with at least this share of its length dark is part of a frame; a line with at least this share paper-coloured is part
// of a gutter. A character or a balloon may reach across a gutter and cover the rest of it
private const val FRAME_LINE = 0.35f
private const val GUTTER_WHITE = 0.55f
private const val GUTTER_DARK = 0.2f
private const val GUTTER_THIRD = 0.35f

// tones this dark are ink
private const val DARK = 0.35f

// a frame is a thin line: not more than this many grid lines thick, and next to its gutter within this many
private const val MOST_FRAME = 9
private const val FRAME_NEXT = 4

// a gutter is not narrower than this and not wider than this share of the page side
private const val LEAST_GUTTER = 0.003f
private const val MOST_GUTTER = 0.12f

// a slice of the page is not smaller than this share of the page side
private const val LEAST_SLICE = 0.05f

private const val MOST_LEVELS = 8

// What a comic page is built from: panels in rows and columns, each framed by a thin dark line with a paper-coloured gutter
// between it and the next. The page is cut across wherever a gutter lies between two frame lines, then each part down, and so on
// until nothing can be cut: the pieces are the panels, already in reading order (rows from the top, the right part of a row
// first for manga). A gutter is found by its two frame lines, so a balloon or a character that reaches across it does not hide
// it, and a white stretch inside a panel is not taken for one. Null when the page has no such structure, or fewer than two panels
internal fun framedPanels(luma: FloatArray, w: Int, h: Int, paper: Float, rtl: Boolean): List<Rect>? {
    val dark = BooleanArray(w * h) { luma[it] <= DARK }
    val white = BooleanArray(w * h) { abs(luma[it] - paper) <= INK_DIFFERENCE }
    val leaves = ArrayList<IntArray>()

    // the places along one axis of a region where it is cut: the middle of each gutter between two frame lines
    fun cuts(x0: Int, y0: Int, x1: Int, y1: Int, byRows: Boolean): List<Int> {
        val lines = if (byRows) y1 - y0 else x1 - x0
        val across = if (byRows) x1 - x0 else y1 - y0
        if (lines < 4 || across < 4) return emptyList()
        val darkN = IntArray(lines)
        val whiteN = IntArray(lines)
        for (y in y0 until y1) for (x in x0 until x1) {
            val line = if (byRows) y - y0 else x - x0
            val i = y * w + x
            if (dark[i]) darkN[line]++
            if (white[i]) whiteN[line]++
        }
        val frame = BooleanArray(lines) { darkN[it] >= across * FRAME_LINE }
        // a gutter is paper right across the region: each third of the line is, so a stack of panels beside a tall panel does
        // not cut the tall one, but a balloon over the gutter (which is paper too) does not hide it
        val thirds = Array(3) { IntArray(lines) }
        for (y in y0 until y1) for (x in x0 until x1) {
            val line = if (byRows) y - y0 else x - x0
            val pos = if (byRows) x - x0 else y - y0
            if (white[y * w + x]) thirds[min(2, pos * 3 / across)][line]++
        }
        val third = across / 3
        val gap = BooleanArray(lines) {
            !frame[it] && darkN[it] <= across * GUTTER_DARK && whiteN[it] >= across * GUTTER_WHITE &&
                (0..2).all { t -> thirds[t][it] >= third * GUTTER_THIRD }
        }
        val side = if (byRows) h else w
        val least = max(2, (side * LEAST_GUTTER).toInt())
        val most = (side * MOST_GUTTER).toInt()
        // the thin frame lines, as (first line, line after the last)
        val frames = ArrayList<IntRange>()
        var i = 0
        while (i < lines) {
            if (!frame[i]) {
                i++
                continue
            }
            var j = i
            while (j < lines && frame[j]) j++
            if (j - i <= MOST_FRAME) frames += i until j
            i = j
        }
        val found = ArrayList<Int>()
        i = 0
        while (i < lines) {
            if (!gap[i]) {
                i++
                continue
            }
            var j = i
            while (j < lines && gap[j]) j++
            val before = frames.any { it.last in (i - FRAME_NEXT) until i }
            val after = frames.any { it.first in j until (j + FRAME_NEXT) }
            if (j - i in least..most && before && after) found += (i + j) / 2
            i = j
        }
        return found
    }

    fun walk(x0: Int, y0: Int, x1: Int, y1: Int, rowsFirst: Boolean, level: Int) {
        if (level < MOST_LEVELS) {
            for (byRows in if (rowsFirst) booleanArrayOf(true, false) else booleanArrayOf(false, true)) {
                val at = cuts(x0, y0, x1, y1, byRows)
                if (at.isEmpty()) continue
                val start = if (byRows) y0 else x0
                val end = if (byRows) y1 else x1
                val edges = listOf(start) + at + listOf(end)
                val side = if (byRows) h else w
                val parts = (0 until edges.size - 1).map { edges[it] to edges[it + 1] }.filter { (a, b) -> b - a >= side * LEAST_SLICE }
                if (parts.size < 2) continue
                // across the page the top part comes first; down it the left part, the right part first for manga
                val ordered = if (!byRows && rtl) parts.reversed() else parts
                for ((a, b) in ordered) {
                    if (byRows) walk(x0, a, x1, b, false, level + 1) else walk(a, y0, b, y1, true, level + 1)
                }
                return
            }
        }
        leaves += intArrayOf(x0, y0, x1, y1)
    }
    walk(0, 0, w, h, true, 0)

    // each piece is the ink inside it; a piece with hardly any is blank paper, a margin, not a panel
    val panels = ArrayList<Rect>()
    for (leaf in leaves) {
        var left = Int.MAX_VALUE
        var top = Int.MAX_VALUE
        var right = -1
        var bottom = -1
        var inked = 0
        for (y in leaf[1] until leaf[3]) for (x in leaf[0] until leaf[2]) {
            if (white[y * w + x]) continue
            inked++
            if (x < left) left = x
            if (x > right) right = x
            if (y < top) top = y
            if (y > bottom) bottom = y
        }
        val area = (leaf[2] - leaf[0]) * (leaf[3] - leaf[1])
        if (right < 0 || inked < area * BLANK_PIECE) continue
        panels += Rect(left.toFloat() / w, top.toFloat() / h, (right + 1f) / w, (bottom + 1f) / h)
    }
    return panels.takeIf { it.size >= 2 }
}

// a piece with less ink than this share of it is blank
private const val BLANK_PIECE = 0.12f
