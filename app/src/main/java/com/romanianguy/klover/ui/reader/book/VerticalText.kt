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
    return code in 0x2E80..0x9FFF ||
        code in 0xAC00..0xD7AF ||
        code in 0x1100..0x11FF ||
        code in 0xF900..0xFAFF ||
        code in 0xFE30..0xFE4F ||
        code in 0xFF00..0xFFEF
}

// the stretches of text from..until that lie on their side, with no upright character inside
internal fun sidewaysRuns(text: String, from: Int, until: Int, stands: (Char) -> Boolean = ::isUpright): List<IntRange> {
    val runs = ArrayList<IntRange>()
    var start = -1
    for (i in from until minOf(until, text.length)) {
        if (stands(text[i])) {
            if (start >= 0) runs += start until i
            start = -1
        } else if (start < 0) {
            start = i
        }
    }
    if (start >= 0) runs += start until minOf(until, text.length)
    return runs
}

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
