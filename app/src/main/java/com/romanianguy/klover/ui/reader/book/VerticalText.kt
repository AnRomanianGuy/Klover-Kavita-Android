package com.romanianguy.klover.ui.reader.book

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText

// Vertical text is laid out as an ordinary horizontal page, a "frame" as wide as the screen is tall, and then turned a
// quarter turn clockwise: its lines stack from the right edge to the left, and the text runs down each one. Letters
// lie on their side that way, which is how Latin text sits in a vertical line. Characters that stand upright in vertical
// writing (Chinese, Japanese, Korean) are taken out of the turned drawing and drawn upright, one by one

// whether a character stands upright in a vertical line instead of lying on its side
internal fun isUpright(c: Char): Boolean {
    val code = c.code
    // the combining marks of kana go with their base character instead
    if (code == 0x3099 || code == 0x309A) return false
    return code in 0x2E80..0x9FFF ||
        code in 0xAC00..0xD7AF ||
        code in 0x1100..0x11FF ||
        code in 0xF900..0xFAFF ||
        code in 0xFE30..0xFE4F ||
        code in 0xFF00..0xFFEF
}

// the same for a code point, which is two chars when it is beyond the first plane
internal fun isUprightCode(cp: Int): Boolean =
    if (cp < 0x10000) isUpright(cp.toChar()) else cp in 0x1B000..0x1B2FF || cp in 0x1F200..0x1F2FF || cp in 0x20000..0x3134F

internal fun hasUpright(text: String): Boolean {
    var i = 0
    while (i < text.length) {
        val cp = text.codePointAt(i)
        if (isUprightCode(cp)) return true
        i += Character.charCount(cp)
    }
    return false
}

private fun joinsPrevious(cp: Int): Boolean {
    val type = Character.getType(cp)
    return type == Character.NON_SPACING_MARK.toInt() ||
        type == Character.ENCLOSING_MARK.toInt() ||
        type == Character.COMBINING_SPACING_MARK.toInt() ||
        cp in 0x1F3FB..0x1F3FF
}

// where the character at [at] ends, never past [until]: a whole code point with the marks and joined characters after it,
// so a surrogate pair, an accent or an emoji sequence is never taken apart
internal fun clusterEnd(text: String, at: Int, until: Int): Int {
    val end = minOf(until, text.length)
    var i = at + Character.charCount(text.codePointAt(at))
    while (i < end) {
        val cp = text.codePointAt(i)
        if (cp == 0x200D) {
            i += 1
            if (i < end) i += Character.charCount(text.codePointAt(i))
        } else if (joinsPrevious(cp)) {
            i += Character.charCount(cp)
        } else {
            break
        }
    }
    return minOf(i, end)
}

// the characters of a reading, one string for each, so a pair of chars stays together
internal fun characterStrings(text: String): List<String> {
    val out = ArrayList<String>()
    var i = 0
    while (i < text.length) {
        val end = clusterEnd(text, i, text.length)
        out += text.substring(i, end)
        i = end
    }
    return out
}

// the stretches of text from..until that lie on their side, with no upright character inside; [also] names places that
// stand upright whatever their character is. A character stands or lies as a whole, marks and all
internal fun sidewaysRuns(
    text: String,
    from: Int,
    until: Int,
    also: (Int) -> Boolean = { false },
    stands: (Int) -> Boolean = ::isUprightCode,
): List<IntRange> {
    val runs = ArrayList<IntRange>()
    val end = minOf(until, text.length)
    var start = -1
    var i = from
    while (i < end) {
        val next = clusterEnd(text, i, end)
        if (stands(text.codePointAt(i)) || (i until next).any(also)) {
            if (start >= 0) runs += start until i
            start = -1
        } else if (start < 0) {
            start = i
        }
        i = next
    }
    if (start >= 0) runs += start until end
    return runs
}

// Tate-chu-yoko: a number of two digits in vertical text stands in the space of one character, its digits side by side and
// upright, instead of lying on its side. These are the places of such numbers within from..until (a longer number, or one
// that is part of a word, is left alone)
internal fun tateChuYoko(text: String, from: Int, until: Int): List<IntRange> {
    val out = ArrayList<IntRange>()
    var i = from.coerceAtLeast(0)
    val end = minOf(until, text.length)
    while (i < end) {
        if (text[i] !in '0'..'9') {
            i++
            continue
        }
        var start = i
        while (start > 0 && text[start - 1] in '0'..'9') start--
        var stop = i
        while (stop < text.length && text[stop] in '0'..'9') stop++
        val alone = (start == 0 || !joinsDigits(text[start - 1])) && (stop >= text.length || !joinsDigits(text[stop])) &&
            !(start >= 2 && text[start - 1] in NUMBER_JOINERS && text[start - 2] in '0'..'9') &&
            !(stop + 1 < text.length && text[stop] in NUMBER_JOINERS && text[stop + 1] in '0'..'9')
        if (stop - start == 2 && alone && start >= from && stop <= end) out += start until stop
        i = stop
    }
    return out
}

// a letter of a word (not an upright character) makes the digits next to it part of that word
private fun joinsDigits(c: Char) = c.isLetter() && !isUpright(c)

// digits on both sides of one of these are one number (3.14, 12:30), not two digits to stand in a cell
private const val NUMBER_JOINERS = ".,:"

// how much of its size a reading is drawn at so [count] characters fit in [room] when each is [size] wide: the readings
// shrink to fit the base, but no further than a floor, past which they overhang instead
internal fun rubyScale(count: Int, room: Float, size: Float): Float {
    if (count <= 0 || size <= 0f || room <= 0f) return RUBY_MIN_SCALE
    val fit = room / (count * size)
    // rounded down in steps so the same few sizes are measured again and again
    return (kotlin.math.floor(fit * 20f) / 20f).coerceIn(RUBY_MIN_SCALE, 1f)
}

private const val RUBY_MIN_SCALE = 0.6f

// where a piece of a frame lands on the screen: the frame is turned about its top right corner onto its page
internal class TurnedBox(val x: Float, val y: Float, val w: Float, val h: Float)

// a frame of width pageH-less layout: (fx, fy) is a place in the frame, a page starts at (pageX, pageY) and is pageW wide.
// Frame x runs down the screen and frame y runs from the right edge of the page towards the left
internal fun turnedBox(fx: Float, fy: Float, fw: Float, fh: Float, pageX: Float, pageY: Float, pageW: Float): TurnedBox =
    TurnedBox(pageX + pageW - fy - fh, pageY + fx, fh, fw)

// a touch on the screen, as a place in the frame of a turned piece (relative to the piece's own top left in the frame);
// x, y and w are the piece's box on the screen
internal fun frameOf(x: Float, y: Float, w: Float, at: Offset): Offset = Offset(at.y - y, x + w - at.x)

internal fun frameOf(p: TextPiece, at: Offset): Offset = frameOf(p.x, p.y, p.w, at)

// an upright character: where its box sits in the layout, and the character measured on its own
internal class Glyph(val cx: Float, val cy: Float, val layout: TextLayoutResult)

// what a turned piece needs besides its layout: the part drawn on its side, and the characters drawn upright
internal class Upright(val sideways: Path?, val glyphs: List<Glyph>)

// draws a turned piece: its frame is put back the way it was laid out, with the same marks, and the upright characters
// are drawn on top of it
internal fun DrawScope.drawTurned(
    p: TextPiece,
    pad: Float,
    color: Color,
    marks: DrawScope.(origin: Offset) -> Unit,
) {
    withTransform({
        translate(p.x + p.w, p.y)
        rotate(90f, Offset.Zero)
    }) {
        clipRect(-pad, 0f, p.h + pad, p.w) {
            val origin = Offset(0f, -p.top)
            marks(origin)
            val up = p.upright
            if (up == null) {
                drawText(p.layout, color = color, topLeft = origin)
            } else {
                val sideways = up.sideways
                if (sideways != null) clipPath(sideways) { drawText(p.layout, color = color, topLeft = origin) }
                for (g in up.glyphs) {
                    val centre = Offset(g.cx, g.cy - p.top)
                    // turned back by the quarter turn the frame is under, so the character stands up on the screen
                    rotate(-90f, centre) {
                        drawText(
                            g.layout,
                            color = color,
                            topLeft = Offset(centre.x - g.layout.size.width / 2f, centre.y - g.layout.size.height / 2f),
                        )
                    }
                }
            }
        }
    }
}
