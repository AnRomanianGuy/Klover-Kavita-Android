package com.romanianguy.klover.ui.reader.book

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.romanianguy.klover.data.prefs.VerticalEnglish
import com.romanianguy.klover.data.prefs.VerticalText
import java.util.IdentityHashMap
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal sealed interface Piece {
    val x: Float
    val y: Float
    val w: Float
    val h: Float
}

internal class TextPiece(
    val block: TextBlock,
    val layout: TextLayoutResult,
    override val x: Float,
    override val y: Float,
    override val w: Float,
    override val h: Float,
    val top: Float,
    val charFrom: Int,
    val charTo: Int,
    // in a vertical page: x, y, w and h are the turned piece's box on the screen, and the layout is drawn turned onto it
    val turned: Boolean = false,
    val upright: Upright? = null,
) : Piece {
    val speechFrom get() = block.speechStart + charFrom
    val speechTo get() = block.speechStart + charTo
}

internal class ImagePiece(
    val image: ImageBlock,
    override val x: Float,
    override val y: Float,
    override val w: Float,
    override val h: Float,
) : Piece

internal class RulePiece(
    override val x: Float,
    override val y: Float,
    val length: Float,
    val vertical: Boolean = false,
) : Piece {
    override val w: Float get() = if (vertical) 1f else length
    override val h: Float get() = if (vertical) length else 1f
}

internal class BookLayout(
    val screens: List<List<Piece>>,
    // vertical writing: the first column of a page is on the right, so the pages turn from the right as well
    val vertical: Boolean = false,
) {
    private val speechFrom: IntArray
    private val speechScreen: IntArray
    private val firstOn: IntArray
    private val reach: IntArray

    init {
        val from = ArrayList<Int>()
        val on = ArrayList<Int>()
        screens.forEachIndexed { index, pieces ->
            for (p in pieces) if (p is TextPiece) {
                from += p.speechFrom
                on += index
            }
        }
        // the parts of a split table row come cell by cell, so the starts are sorted for the search
        val order = from.indices.sortedBy { from[it] }
        speechFrom = IntArray(order.size) { from[order[it]] }
        speechScreen = IntArray(order.size) { on[order[it]] }
        firstOn = IntArray(screens.size) { -1 }
        val last = IntArray(screens.size) { -1 }
        for (k in from.indices) {
            val s = on[k]
            if (firstOn[s] < 0 || from[k] < firstOn[s]) firstOn[s] = from[k]
            if (from[k] > last[s]) last[s] = from[k]
        }
        var peak = -1
        reach = IntArray(screens.size) {
            peak = max(peak, last[it])
            peak
        }
    }

    val count: Int get() = screens.size.coerceAtLeast(1)

    val hasText: Boolean get() = speechFrom.isNotEmpty()

    fun screenOfSpeech(offset: Int): Int {
        if (speechFrom.isEmpty()) return 0
        var lo = 0
        var hi = speechFrom.lastIndex
        var found = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (speechFrom[mid] <= offset) {
                found = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return speechScreen[found]
    }

    fun firstSpeechOn(screen: Int): Int {
        if (speechFrom.isEmpty()) return 0
        if (screen >= screens.size) return speechFrom.last()
        val s = screen.coerceAtLeast(0)
        // a screen with no text starts from the latest speech before it
        return if (firstOn[s] >= 0) firstOn[s] else if (reach[s] >= 0) reach[s] else speechFrom.first()
    }
}

private class Laid(
    val block: BookBlock,
    val layout: TextLayoutResult?,
    val indentPx: Float,
    val imageW: Float,
    val imageH: Float,
    val before: Float,
    val after: Float,
    val keepWithNext: Boolean,
    val rightPx: Float = 0f,
    val table: TableLaid? = null,
    val float: FloatGroup? = null,
    // the big letter of a drop cap, which stands where a floated picture would
    val cap: CapLaid? = null,
)

// [dy] is where the letter's line stands against the top of the group, so its baseline meets a baseline of the text beside it
private class CapLaid(val block: TextBlock, val layout: TextLayoutResult, val w: Float, val dy: Float)

private class FloatText(
    val block: TextBlock,
    val layout: TextLayoutResult,
    val x: Float,
    val width: Float,
    val y: Float,
    val fromLine: Int,
    val toLine: Int,
)

private class FloatGroup(val side: Int, val gap: Float, val height: Float, val texts: List<FloatText>)

private class Slot(val index: Int, val src: String, val alt: String)

// a picture in a table cell, x and y being its top left inside the cell's content
private class CellPicture(val image: ImageBlock, val x: Float, val y: Float, val w: Float, val h: Float)

// [rows] is how many rows the cell covers, counting its own; [height] is its content (text and pictures), without padding.
// The text starts [textX] in from the content's left edge and is [textW] wide, narrower than the cell when a picture is beside it
private class CellLaid(
    val block: TextBlock?,
    val layout: TextLayoutResult?,
    val pictures: List<CellPicture>,
    val x: Float,
    val w: Float,
    val column: Int,
    val columns: Int,
    var rows: Int,
    val height: Float,
    val textX: Float,
    val textW: Float,
)

private class RowLaid(val cells: List<CellLaid>, val height: Float)

private class TableLaid(
    val rows: List<RowLaid>,
    val width: Float,
    val padX: Float,
    val padY: Float,
    val columnX: FloatArray,
) {
    // the rows from [row] on that have to stay together because a cell reaches down through them; the end is exclusive
    fun groupEnd(row: Int): Int {
        var end = row + 1
        var i = row
        while (i < end && i < rows.size) {
            for (cell in rows[i].cells) end = max(end, i + cell.rows)
            i++
        }
        return min(end, rows.size)
    }

    fun height(from: Int, to: Int): Float = (from until to).sumOf { rows[it].height.toDouble() }.toFloat()
}

// the reading over a base is half the size of it
private const val RUBY_SIZE = 0.5f

// a drop cap sinks as many lines as the big letter is tall in lines, to within this share of it
private const val DROP_CAP_FILL = 0.85f

// a capital is about this tall in ems, whatever the font
private const val CAP_HEIGHT = 0.7f

// the biggest first letter that stays on its line (the parser's MAX_INITIAL)
private const val MAX_INITIAL_SIZE = 2.4f

// the paragraph without its drop cap: the first letter stays on the line, no bigger than a plain big first letter
private fun TextBlock.withoutDropCap(bookStyles: Boolean): TextBlock {
    val cut = dropLength
    val spans = ArrayList<Span>()
    for (sp in this.spans) {
        if (sp.start >= cut || sp.fmt.sizeRel <= 1f) {
            spans += sp
            continue
        }
        val size = if (bookStyles) min(sp.fmt.sizeRel, MAX_INITIAL_SIZE) else 1f
        spans += Span(sp.start, min(sp.end, cut), sp.fmt.copy(sizeRel = size))
        if (sp.end > cut) spans += Span(cut, sp.end, sp.fmt)
    }
    return copy(spans = spans, dropLength = 0)
}

// at most this much of a screen is given to one picture in a table cell
private const val CELL_PICTURE_SHARE = 0.6f

// a cell this wide (in ems) with a picture and text sets them side by side, the picture taking at most this share
private const val BESIDE_CELL_EM = 14f
private const val BESIDE_PICTURE_SHARE = 0.4f

// the book's colour is used only when it can be read on the page
private const val MIN_CONTRAST = 3f

private fun contrast(a: Color, b: Color): Float {
    val la = a.luminance() + 0.05f
    val lb = b.luminance() + 0.05f
    return if (la > lb) la / lb else lb / la
}

private fun TextBlock.annotated(
    style: BookStyle,
    baseSp: Float,
    fonts: Map<String, FontFamily> = emptyMap(),
    wider: List<Pair<Int, TextUnit>> = emptyList(),
    stacked: Boolean = false,
): AnnotatedString = buildAnnotatedString {
    // a stacked line is one word, so the spaces become line breaks; the text keeps its length and so its places
    append(if (stacked) text.replace(' ', '\n') else text)
    for (s in spans) {
        val f = s.fmt
        val decoration = when {
            (f.underline || f.link != null) && f.strike ->
                TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
            f.underline || f.link != null -> TextDecoration.Underline
            f.strike -> TextDecoration.LineThrough
            else -> null
        }
        val own = f.color?.takeIf { style.bookStyles && contrast(it, style.background) >= MIN_CONTRAST }
        val span = SpanStyle(
            color = if (f.link != null) style.link else own ?: Color.Unspecified,
            fontWeight = if (f.bold) FontWeight.Bold else null,
            fontStyle = if (f.italic) FontStyle.Italic else null,
            fontFamily = if (f.mono) FontFamily.Monospace else f.font?.takeIf { style.bookStyles }?.let { fonts[it] },
            fontSize = if (f.sizeRel != 1f) (baseSp * scale * f.sizeRel).sp else TextUnit.Unspecified,
            letterSpacing = if (style.bookStyles && f.spacing != 0f) (f.spacing * baseSp * scale).sp else TextUnit.Unspecified,
            baselineShift = when (f.baseline) {
                1 -> BaselineShift.Superscript
                -1 -> BaselineShift.Subscript
                else -> null
            },
            textDecoration = decoration,
        )
        if (span != EMPTY_SPAN) addStyle(span, s.start, s.end)
    }
    for ((at, spacing) in wider) addStyle(SpanStyle(letterSpacing = spacing), at, at + 1)
    // word spacing is a little extra after each space, on top of the spacing the space has otherwise (a style replaces it)
    if (style.wordSpacing > 0f && !stacked && kind != Kind.Pre) {
        val size = baseSp * scale
        val extra = style.wordSpacing * size
        val global = if (style.letterSpacing > 0f) size * style.letterSpacing else 0f
        val set = HashMap<Int, Float>()
        for ((at, spacing) in wider) set[at] = spacing.value
        for (i in text.indices) {
            if (text[i] != ' ') continue
            val own = if (style.bookStyles) spans.firstOrNull { i >= it.start && i < it.end }?.fmt?.spacing ?: 0f else 0f
            addStyle(SpanStyle(letterSpacing = ((set[i] ?: (global + own * size)) + extra).sp), i, i + 1)
        }
    }
}

private val EMPTY_SPAN = SpanStyle()

// ruby sits in extra room above each line of a vertical block, as much as this many lines of the font size
private const val RUBY_LEADING = 0.6f

private fun TextBlock.plainTextStyle(style: BookStyle, baseSp: Float, rubyRoom: Boolean): TextStyle {
    val size = baseSp * scale
    val rubyExtra = if (rubyRoom && spans.any { it.fmt.ruby != null }) RUBY_LEADING else 0f
    val short = text.length <= 200
    val align = when {
        align == Align.Center && (short || kind == Kind.Heading) -> TextAlign.Center
        align == Align.End && (short || kind == Kind.Heading) -> TextAlign.End
        align == Align.Start && kind == Kind.Heading -> TextAlign.Start
        kind == Kind.Heading || kind == Kind.Pre -> TextAlign.Start
        style.justify -> TextAlign.Justify
        else -> TextAlign.Start
    }
    val first = box.firstEm
    val indent = when {
        continued -> TextIndent.None
        hang > 0f -> TextIndent(0.sp, (hang * size).sp)
        style.bookStyles && first != null && kind == Kind.Para -> TextIndent((first.coerceAtLeast(0f) * baseSp).sp, 0.sp)
        style.indent && kind == Kind.Para -> TextIndent((1.5f * size).sp, 0.sp)
        else -> TextIndent.None
    }
    return TextStyle(
        color = style.text,
        fontSize = size.sp,
        fontFamily = style.fontFamily,
        fontWeight = FontWeight(style.fontWeight),
        letterSpacing = if (style.letterSpacing > 0f) (size * style.letterSpacing).sp else TextUnit.Unspecified,
        lineHeight = (size * (style.lineHeight + rubyExtra)).sp,
        // the extra room for ruby goes above the line, which in a turned frame is the right of the column
        lineHeightStyle = LineHeightStyle(
            if (rubyExtra > 0f) LineHeightStyle.Alignment.Bottom else LineHeightStyle.Alignment.Center,
            LineHeightStyle.Trim.None,
        ),
        textAlign = align,
        textDirection = TextDirection.Content,
        hyphens = if (style.hyphenate && kind != Kind.Pre) Hyphens.Auto else Hyphens.None,
        lineBreak = LineBreak.Paragraph,
        textIndent = indent,
    )
}

// one screen is one view width; columns are as wide as the style allows and the gap is twice the padding.
// paragraphs split by line (two lines minimum per side), headings stay with their text,
// pictures and table rows aren't split
internal fun layoutBook(
    model: BookModel,
    style: BookStyle,
    widthPx: Int,
    heightPx: Int,
    density: Density,
    direction: LayoutDirection,
    resolver: FontFamily.Resolver,
    imageSizes: Map<String, IntSize>,
    fonts: Map<String, FontFamily>,
    checkActive: () -> Unit,
): BookLayout {
    val dp = density.density
    val side = style.sidePadDp * dp
    val top = style.topPadDp * dp
    val bottom = style.bottomPadDp * dp
    val n = style.columns.coerceAtLeast(1)
    val gap = side * 2
    val vertical = when (style.vertical) {
        VerticalText.Off -> false
        VerticalText.Books -> model.vertical
        VerticalText.All -> true
    }
    // with no Chinese, Japanese or Korean in the section nothing stands upright by itself; the setting says what does: the
    // letters, one under another, or the words, as narrow columns of one word per line
    val noCjk = vertical && model.blocks.none { it is TextBlock && hasUpright(it.text) }
    val lettersUpright = noCjk && style.verticalEnglish == VerticalEnglish.Letters
    val stacked = noCjk && style.verticalEnglish == VerticalEnglish.Words
    // any other vertical section is laid out as a frame as wide as the page is tall, and turned when its pieces are placed
    val turned = vertical && !stacked
    fun TextBlock.textStyle(style: BookStyle, baseSp: Float): TextStyle = plainTextStyle(style, baseSp, rubyRoom = turned)
    val pageW = ((widthPx - 2 * side - (n - 1) * gap) / n).coerceAtLeast(64f)
    // lines of a vertical page run to the full length of the page, so they stop short of the read-aloud player at the bottom
    val pageH = (heightPx - top - bottom - if (vertical) VERTICAL_END_GAP_DP * dp else 0f).coerceAtLeast(64f)
    val baseSp = style.fontSizeDp.toFloat()
    val em = with(density) { baseSp.sp.toPx() }
    val paraGap = (style.paragraphGap ?: DEFAULT_PARAGRAPH_GAP) * em
    val bookSpacing = style.bookStyles && style.paragraphGap == null

    val measurer = TextMeasurer(resolver, density, direction, 0)

    // a stacked column is as wide as the widest word, found from the longest words of every block
    val stackW = if (stacked) {
        var widest = 0f
        for (b in model.blocks) {
            if (b !is TextBlock) continue
            val textStyle = b.textStyle(style, baseSp)
            for (word in b.text.split(WHITESPACE).sortedByDescending { it.length }.take(2)) {
                if (word.isEmpty()) continue
                widest = max(widest, measurer.measure(AnnotatedString(word), textStyle, constraints = Constraints()).size.width.toFloat())
            }
        }
        val room = max(4f * em, widthPx - 2 * side)
        (widest * 1.08f + 0.4f * em).coerceIn(4f * em, room)
    } else {
        0f
    }
    val stackGap = 0.9f * em
    val colW = if (turned) pageH else if (stacked) stackW else pageW
    val colH = if (turned) pageW else pageH
    // stacked columns fill the screen, the first of them at the right
    val perScreen = if (stacked) ((widthPx - 2 * side + stackGap) / (colW + stackGap)).toInt().coerceAtLeast(1) else n

    val slots = IdentityHashMap<TextLayoutResult, List<Slot>>()

    // room for each inline picture: what the book asks for, else a bit more than the line height in the
    // picture's shape (square until known)
    fun placeholders(block: TextBlock, width: Float): Pair<List<AnnotatedString.Range<Placeholder>>, List<Slot>> {
        val ranges = ArrayList<AnnotatedString.Range<Placeholder>>()
        val found = ArrayList<Slot>()
        for (sp in block.spans) {
            val image = sp.fmt.image ?: continue
            for (i in sp.start until sp.end) {
                if (block.text.getOrNull(i) != PICTURE_CHAR) continue
                val emPx = with(density) { (baseSp * block.scale * sp.fmt.sizeRel).sp.toPx() }
                val natural = imageSizes[image.src]
                val aspect = if (natural != null && natural.height > 0) natural.width.toFloat() / natural.height else 1f
                val askedHeight = image.heightEm?.times(emPx)
                val askedWidth = image.widthEm?.times(emPx)
                val tall = askedHeight ?: askedWidth?.div(aspect) ?: (1.15f * emPx)
                val broad = askedWidth ?: (tall * aspect)
                val height = tall.coerceIn(0.3f * emPx, 3f * emPx)
                // in a turned frame the picture's height runs along the line and its width across it, so the page's width is its room
                val wide = broad.coerceAtMost((if (turned) colH else width) * 0.9f).coerceAtLeast(0.3f * emPx)
                val along = if (turned) height else wide
                val across = if (turned) wide else height
                ranges += AnnotatedString.Range(
                    Placeholder(with(density) { along.toSp() }, with(density) { across.toSp() }, PlaceholderVerticalAlign.TextCenter),
                    i,
                    i + 1,
                )
                found += Slot(i, image.src, image.alt)
            }
        }
        return ranges to found
    }

    fun measureOnce(
        block: TextBlock,
        text: TextStyle,
        width: Float,
        style: BookStyle,
        wider: List<Pair<Int, TextUnit>> = emptyList(),
    ): TextLayoutResult {
        val (ranges, found) = placeholders(block, width)
        val result = measurer.measure(
            text = block.annotated(style, baseSp, fonts, wider, stacked),
            style = text,
            placeholders = ranges,
            // the whole width, so centred and right aligned lines have room to move in
            constraints = width.toInt().coerceAtLeast(1).let { Constraints(minWidth = it, maxWidth = it) },
            layoutDirection = direction,
            density = density,
            fontFamilyResolver = resolver,
            skipCache = true,
        )
        if (found.isNotEmpty()) slots[result] = found
        return result
    }

    // a picture's place in the text is not a letter, whatever the setting
    fun stands(cp: Int) = isUprightCode(cp) || (lettersUpright && cp != PICTURE_CHAR.code && !Character.isWhitespace(cp))

    // upright letters follow each other at an even step along the line, whatever their width, so each is given the
    // letter spacing that makes up the difference. A space takes a bigger step, so where a word ends can be seen, and
    // punctuation a smaller one, so it stays with the word it ends. A character is a whole code point with its marks, and
    // all its chars carry its spacing
    val naturalWidths = HashMap<Pair<String, Float>, Float>()
    fun evenSteps(block: TextBlock, text: TextStyle): List<Pair<Int, TextUnit>> {
        val out = ArrayList<Pair<Int, TextUnit>>()
        var i = 0
        while (i < block.text.length) {
            val end = clusterEnd(block.text, i, block.text.length)
            val cp = block.text.codePointAt(i)
            if (cp != PICTURE_CHAR.code) {
                val one = block.text.substring(i, end)
                val step = em * block.scale * when {
                    Character.isWhitespace(cp) -> WORD_GAP_STEP
                    cp < 0x80 && cp.toChar() in TRAILING_PUNCTUATION -> PUNCTUATION_STEP
                    else -> LETTER_STEP
                }
                val natural = naturalWidths.getOrPut(one to block.scale) {
                    // on its own, without the first-line indent a paragraph would add
                    val alone = text.copy(textIndent = TextIndent.None, textAlign = TextAlign.Start)
                    measurer.measure(AnnotatedString(one), alone, constraints = Constraints()).size.width.toFloat()
                }
                val extra = with(density) { (step - natural).toSp() }
                for (k in i until end) out += k to extra
            }
            i = end
        }
        return out
    }

    // Android drops letter-spacing under its own justification, so justify here: lay the paragraph out ragged
    // with its spacing, then share each line's leftover space among its spaces (lines with few spaces stay as they are)
    fun measure(block: TextBlock, laidOut: TextStyle, width: Float, style: BookStyle): TextLayoutResult {
        if (lettersUpright) {
            val lines = laidOut.copy(textAlign = TextAlign.Start, hyphens = Hyphens.None)
            // the spaces' own step is not overwritten by word spacing
            return measureOnce(block, lines, width, style.copy(wordSpacing = 0f), evenSteps(block, laidOut))
        }
        val text = if (stacked) laidOut.copy(textAlign = TextAlign.Center, textIndent = TextIndent.None) else laidOut
        val plain = measureOnce(block, text, width, style)
        if (text.textAlign != TextAlign.Justify || !style.bookStyles || block.spans.none { it.fmt.spacing != 0f }) return plain
        val ragged = text.copy(textAlign = TextAlign.Start)
        val first = measureOnce(block, ragged, width, style)
        val wider = ArrayList<Pair<Int, TextUnit>>()
        for (line in 0 until first.lineCount - 1) {
            val end = first.getLineEnd(line, visibleEnd = true)
            val spaces = (first.getLineStart(line) until end).filter { block.text[it] == ' ' }
            if (spaces.isEmpty()) continue
            val slack = width - first.getLineRight(line) - 1f
            if (slack <= 0.5f) continue
            val each = slack / spaces.size
            if (each > 0.6f * em * block.scale) continue
            val global = if (style.letterSpacing > 0f) baseSp * block.scale * style.letterSpacing else 0f
            for (i in spaces) {
                val own = block.spans.firstOrNull { i >= it.start && i < it.end }?.fmt?.spacing ?: 0f
                wider += i to (global + own * baseSp * block.scale + with(density) { each.toSp().value }).sp
            }
        }
        return if (wider.isEmpty()) first else measureOnce(block, ragged, width, style, wider)
    }

    fun inlinePieces(piece: TextPiece): List<ImagePiece> {
        val found = slots[piece.layout] ?: return emptyList()
        val rects = piece.layout.placeholderRects
        val out = ArrayList<ImagePiece>()
        for ((k, slot) in found.withIndex()) {
            if (slot.index < piece.charFrom || slot.index >= piece.charTo) continue
            val r = rects.getOrNull(k) ?: continue
            out += ImagePiece(ImageBlock(slot.src, slot.alt), piece.x + r.left, piece.y - piece.top + r.top, r.width, r.height)
        }
        return out
    }

    // a character measured on its own depends on the style it is measured in too (the block's size and line height)
    val glyphs = HashMap<Triple<String, List<SpanStyle>, TextStyle>, TextLayoutResult>()

    // the characters of a turned piece that stand upright, and the clip that leaves them out of the part drawn on its side
    fun uprightOf(piece: TextPiece): Upright? {
        val text = piece.block.text
        val from = piece.charFrom
        val until = min(piece.charTo, text.length)
        var anyStands = false
        var at = from
        while (at < until && !anyStands) {
            anyStands = stands(text.codePointAt(at))
            at = clusterEnd(text, at, until)
        }
        val hasRuby = piece.block.spans.any { it.fmt.ruby != null && it.end > from && it.start < until }
        if (!anyStands && !hasRuby) return null
        val annotated = piece.block.annotated(style, baseSp, fonts)
        // the vertical forms of brackets, dashes and punctuation, where the font has them
        val base = piece.block.textStyle(style, baseSp).copy(
            fontFeatureSettings = "vert",
            textAlign = TextAlign.Start,
            textIndent = TextIndent.None,
            hyphens = Hyphens.None,
        )
        val found = ArrayList<Glyph>()
        var i = from
        while (i < until) {
            val end = clusterEnd(text, i, until)
            if (stands(text.codePointAt(i))) {
                val covering = annotated.spanStyles.filter { i >= it.start && i < it.end }.map { it.item }
                val one = glyphs.getOrPut(Triple(text.substring(i, end), covering, base)) {
                    measurer.measure(
                        text = annotated.subSequence(i, end),
                        style = base,
                        constraints = Constraints(),
                        layoutDirection = direction,
                        density = density,
                        fontFamilyResolver = resolver,
                    )
                }
                val box = piece.layout.getBoundingBox(i)
                found += Glyph(box.center.x, box.center.y, one)
            }
            i = end
        }
        // the readings (ruby) of the characters, small and upright over the right of the column, one after another along the base
        val small = HashMap<Pair<String, Float>, TextLayoutResult>()
        val rubySize = baseSp * piece.block.scale * RUBY_SIZE
        val frameW = piece.layout.size.width.toFloat()
        for (span in piece.block.spans) {
            val reading = span.fmt.ruby ?: continue
            val a = max(span.start, from)
            val b = min(span.end, until)
            if (a >= b || span.end <= span.start) continue
            val units = characterStrings(reading)
            val baseCount = text.codePointCount(span.start, span.end)
            var runStart = a
            while (runStart < b) {
                val line = piece.layout.getLineForOffset(runStart)
                var runEnd = runStart + 1
                while (runEnd < b && piece.layout.getLineForOffset(runEnd) == line) runEnd++
                // the share of the reading that belongs to this stretch of the base
                val share = units.size.toFloat() / baseCount
                val r0 = (text.codePointCount(span.start, runStart) * share).roundToInt().coerceIn(0, units.size)
                val r1 = (text.codePointCount(span.start, runEnd) * share).roundToInt().coerceIn(r0, units.size)
                val chars = units.subList(r0, r1)
                if (chars.isNotEmpty()) {
                    val left = piece.layout.getBoundingBox(runStart).left
                    // the last character of the stretch may be a pair of chars, which is measured from its first
                    val lastAt = if (runEnd - 2 >= runStart && Character.isHighSurrogate(text[runEnd - 2])) runEnd - 2 else runEnd - 1
                    val right = piece.layout.getBoundingBox(lastAt).right
                    val stepPx = with(density) { rubySize.sp.toPx() }
                    // a reading longer than its base is drawn smaller to fit, down to a floor, and past that it overhangs
                    val scale = rubyScale(chars.size, right - left, stepPx)
                    val step = stepPx * scale
                    val size = rubySize * scale
                    val total = step * chars.size
                    val start = (left + ((right - left) - total) / 2f).coerceIn(0f, max(0f, frameW - total))
                    val top = piece.layout.getLineTop(line)
                    for ((k, ch) in chars.withIndex()) {
                        val layout = small.getOrPut(ch to size) {
                            measurer.measure(
                                text = AnnotatedString(ch),
                                style = base.copy(fontSize = size.sp, lineHeight = TextUnit.Unspecified, letterSpacing = TextUnit.Unspecified),
                                constraints = Constraints(),
                                layoutDirection = direction,
                                density = density,
                                fontFamilyResolver = resolver,
                            )
                        }
                        found += Glyph(start + (k + 0.5f) * step, top + 0.62f * stepPx, layout)
                    }
                }
                runStart = runEnd
            }
        }
        // a two digit number among upright characters stands up too, as one cell
        val grouped = if (turned && !lettersUpright) tateChuYoko(text, from, until) else emptyList()
        val groupedAt = HashSet<Int>()
        for (run in grouped) {
            val whole = measurer.measure(
                text = annotated.subSequence(run.first, run.last + 1),
                style = base.copy(fontFeatureSettings = null),
                constraints = Constraints(),
                layoutDirection = direction,
                density = density,
                fontFamilyResolver = resolver,
            )
            val a = piece.layout.getBoundingBox(run.first)
            val b = piece.layout.getBoundingBox(run.last)
            found += Glyph((a.center.x + b.center.x) / 2f, (a.center.y + b.center.y) / 2f, whole)
            groupedAt.addAll(run)
        }
        val sideways = sidewaysRuns(text, from, until, also = { it in groupedAt }, stands = ::stands)
            .filter { run -> run.any { !text[it].isWhitespace() } }
        val clip = if (sideways.isEmpty()) {
            null
        } else {
            Path().also { all -> for (run in sideways) all.addPath(piece.layout.getPathForRange(run.first, run.last + 1)) }
        }
        return Upright(clip, found)
    }

    fun spacing(block: TextBlock): Pair<Float, Float> {
        val size = em * block.scale
        var (before, after) = when (block.kind) {
            Kind.Heading -> (1.0f * size) to (0.45f * size)
            Kind.ListItem -> 0f to (0.25f * em)
            else -> 0f to paraGap
        }
        if (bookSpacing && block.kind != Kind.Pre) {
            block.box.beforeEm?.let { before = it * em }
            block.box.afterEm?.let { after = it * em }
        }
        // the rest of a paragraph below a picture follows on from the lines above
        if (block.continued) before = 0f
        return before to after
    }

    // the room a picture has as the reader sees it: on a turned page the frame's width is the page's height
    val upW = if (turned) colH else colW
    val upH = if (turned) colW else colH

    fun pictureSize(block: ImageBlock): Pair<Float, Float> {
        val natural = block.natural ?: imageSizes[block.src]
        var w: Float
        var h: Float
        if (natural != null && natural.width > 0 && natural.height > 0) {
            w = natural.width * dp
            h = natural.height * dp
        } else {
            // not measured yet: use a plausible frame, fixed once the size is known
            w = upW
            h = upW * 0.75f
        }
        val wantedW = block.widthShare?.let { upW * it } ?: block.widthDp?.let { it * dp }
        if (wantedW != null) {
            h = if (block.heightDp != null && block.widthShare == null) block.heightDp * dp else h * wantedW / w
            w = wantedW
        } else if (block.heightDp != null) {
            w = w * block.heightDp * dp / h
            h = block.heightDp * dp
        }
        val scale = min(1f, min(upW / w, upH / h))
        return (w * scale) to (h * scale)
    }

    fun table(t: TableBlock): TableLaid {
        val padX = 0.6f * em
        val padY = 0.35f * em
        val plain = style.copy(justify = false, indent = false, bookStyles = false)
        val columns = t.rows.maxOf { row -> row.sumOf { it.span } }.coerceAtLeast(1)
        val wanted = FloatArray(columns) { 2 * padX + em }
        val least = FloatArray(columns) { 2 * padX + em }
        for (row in t.rows) {
            var c = 0
            for (cell in row) {
                val b = cell.block
                if (b != null && cell.span == 1) {
                    val natural = measurer.measure(
                        text = b.annotated(plain, baseSp),
                        style = b.textStyle(plain, baseSp),
                        constraints = Constraints(),
                        layoutDirection = direction,
                        density = density,
                        fontFamilyResolver = resolver,
                        skipCache = true,
                    ).size.width
                    wanted[c] = max(wanted[c], natural + 2 * padX)
                    val word = b.text.split(WHITESPACE).maxByOrNull { it.length }.orEmpty()
                    if (word.isNotEmpty()) {
                        val w = measurer.measure(AnnotatedString(word), b.textStyle(plain, baseSp), constraints = Constraints()).size.width
                        least[c] = max(least[c], w * 1.1f + 2 * padX)
                    }
                }
                if (cell.span == 1) {
                    // a picture asks for its own width, and gives way to a few ems when the table is tight
                    val pictureW = cell.images.maxOfOrNull { pictureSize(it).first } ?: 0f
                    if (pictureW > 0f) {
                        wanted[c] = max(wanted[c], pictureW + 2 * padX)
                        least[c] = max(least[c], min(pictureW, 6 * em) + 2 * padX)
                    }
                }
                c += cell.span
            }
        }
        for (i in wanted.indices) wanted[i] = max(wanted[i], least[i])
        val total = wanted.sum()
        val leastSum = least.sum()
        val widths = FloatArray(columns) {
            when {
                total <= colW && total >= colW * 0.5f -> colW * wanted[it] / total
                total <= colW -> wanted[it]
                // too wide: each column keeps its longest word, the rest goes to the columns that want more
                leastSum >= colW -> colW * least[it] / leastSum
                else -> least[it] + (colW - leastSum) * (wanted[it] - least[it]) / (total - leastSum)
            }
        }
        val columnX = FloatArray(columns + 1)
        for (i in 0 until columns) columnX[i + 1] = columnX[i] + widths[i]
        val laidRows = t.rows.mapIndexed { r, row ->
            var c = 0
            val cells = ArrayList<CellLaid>()
            for (cell in row) {
                val end = min(columns, c + cell.span)
                val w = columnX[end] - columnX[c]
                val b = cell.block
                if (b != null || cell.images.isNotEmpty()) {
                    checkActive()
                    val inner = (w - 2 * padX).coerceAtLeast(1f)
                    var layout: TextLayoutResult? = null
                    var content = 0f
                    var textX = 0f
                    var textW = inner
                    val pictures = ArrayList<CellPicture>()
                    // a wide cell with one picture and text puts the picture on the left with the text beside it
                    val image = cell.images.singleOrNull()
                    if (b != null && image != null && inner >= BESIDE_CELL_EM * em) {
                        val (pw0, ph0) = pictureSize(image)
                        val fit = min(1f, min(inner * BESIDE_PICTURE_SHARE / pw0, colH * CELL_PICTURE_SHARE / ph0))
                        val gap = 0.6f * em
                        val room = inner - pw0 * fit - gap
                        if (room >= 6 * em) {
                            layout = measure(b, b.textStyle(plain, baseSp), room, plain)
                            pictures += CellPicture(image, 0f, 0f, pw0 * fit, ph0 * fit)
                            content = max(layout.size.height.toFloat(), ph0 * fit)
                            textX = pw0 * fit + gap
                            textW = room
                        }
                    }
                    if (layout == null) {
                        layout = b?.let { measure(it, it.textStyle(plain, baseSp), inner, plain) }
                        content = layout?.size?.height?.toFloat() ?: 0f
                        for (picture in cell.images) {
                            val (pw, ph) = pictureSize(picture)
                            val fit = min(1f, min(inner / pw, colH * CELL_PICTURE_SHARE / ph))
                            if (content > 0f) content += 0.4f * em
                            pictures += CellPicture(picture, (inner - pw * fit) / 2f, content, pw * fit, ph * fit)
                            content += ph * fit
                        }
                    }
                    val rows = min(cell.rows, t.rows.size - r)
                    cells += CellLaid(b, layout, pictures, columnX[c], w, c, end - c, rows, content, textX, textW)
                }
                c += cell.span
            }
            cells
        }
        // a row is as tall as what only it holds; a cell reaching down into more rows gives the last of them what it lacks
        fun rowHeights(): FloatArray {
            val heights = FloatArray(laidRows.size) { r ->
                (laidRows[r].filter { it.rows == 1 }.maxOfOrNull { it.height } ?: 0f) + 2 * padY
            }
            for ((r, cells) in laidRows.withIndex()) {
                for (cell in cells) {
                    if (cell.rows <= 1) continue
                    val last = r + cell.rows - 1
                    val have = (r..last).sumOf { heights[it].toDouble() }.toFloat()
                    val need = cell.height + 2 * padY
                    if (need > have) heights[last] += need - have
                }
            }
            return heights
        }
        var heights = rowHeights()
        // rows tied together by a reaching cell are kept on one screen; when that is more than a screen, the cell stays
        // in its own row instead so the table can break between rows
        var flattened = false
        var first = 0
        while (first < laidRows.size) {
            var end = first + 1
            var i = first
            while (i < end && i < laidRows.size) {
                for (cell in laidRows[i]) end = max(end, i + cell.rows)
                i++
            }
            end = min(end, laidRows.size)
            if (end > first + 1 && (first until end).sumOf { heights[it].toDouble() } > colH) {
                for (j in first until end) for (cell in laidRows[j]) cell.rows = 1
                flattened = true
            }
            first = end
        }
        if (flattened) heights = rowHeights()
        return TableLaid(laidRows.mapIndexed { r, cells -> RowLaid(cells, heights[r]) }, columnX[columns], padX, padY, columnX)
    }

    // a picture the book floats to a side, with the text after it flowing round: lines beside the picture are
    // laid out narrower, and if the paragraph goes on below, the rest becomes its own block at full width.
    // Null when it's better on its own: size unknown, too wide, or no text follows
    val blocks = ArrayList(model.blocks)

    fun floating(i: Int): Pair<Laid, Int>? {
        if (turned || stacked) return null
        val image = blocks[i] as ImageBlock
        if (image.natural == null && imageSizes[image.src] == null && image.widthShare == null && image.widthDp == null) return null
        val (w, h) = pictureSize(image)
        if (w > colW * 0.75f || w < 8f) return null
        val gap = 0.8f * em
        val limit = min(h, colH)
        val texts = ArrayList<FloatText>()
        var used = 0f
        var previousAfter = 0f
        var consumed = 1
        var j = i + 1
        while (j < blocks.size && used < limit - 0.5f) {
            // a drop cap beside a picture has nothing to sink into, so its letter stays on the line
            val t = (blocks[j] as? TextBlock)?.let { if (it.dropLength > 0) it.withoutDropCap(style.bookStyles) else it } ?: break
            if (t.kind == Kind.Heading || t.kind == Kind.Pre) break
            val book = style.bookStyles
            val indent = ((if (book) t.box.indent else t.indent) * 1.4f + (if (book) t.box.leftEm else 0f)) * em
            val right = if (book) t.box.rightEm * em else 0f
            val width = colW - w - gap - indent - right
            if (width < 6 * em) break
            val layout = measure(t, t.textStyle(style, baseSp), width, style)
            val (before, after) = spacing(t)
            val start = if (texts.isEmpty()) 0f else used + max(previousAfter, before)
            if (start >= limit - 0.5f) break
            var lines = 0
            while (lines < layout.lineCount && start + layout.getLineTop(lines) < limit - 0.5f) lines++
            if (lines == 0) break
            texts += FloatText(t, layout, indent, width, start, 0, lines)
            used = start + layout.getLineBottom(lines - 1)
            previousAfter = after
            if (lines < layout.lineCount) {
                blocks[j] = t.slice(layout.getLineEnd(lines - 1))
                consumed = j - i
                break
            }
            j++
            consumed = j - i
        }
        if (texts.isEmpty()) return null
        val group = FloatGroup(image.side, gap, max(h, used), texts)
        return Laid(image, null, 0f, w, h, 0.3f * em, paraGap, false, float = group) to consumed
    }

    // A drop cap: the big first letter stands at the left and the first lines of the paragraph run short beside it, the rest
    // of the paragraph becoming a block of its own at full width. Null when it is better as a plain big letter
    fun dropCap(block: TextBlock): Pair<Laid, TextBlock?>? {
        val cut = block.dropLength
        if (turned || stacked || !style.bookStyles || direction != LayoutDirection.Ltr || cut <= 0 || cut >= block.text.length) return null
        val letter = block.copy(
            text = block.text.substring(0, cut),
            spans = block.spans.mapNotNull { sp -> if (sp.start >= cut) null else Span(sp.start, minOf(sp.end, cut), sp.fmt) },
            continued = true,
            dropLength = 0,
            box = block.box.copy(firstEm = 0f, leftEm = 0f, rightEm = 0f),
        )
        // start aligned, so the width is the letter's own whatever the paragraph's alignment
        val capLayout = measure(letter, letter.textStyle(style, baseSp).copy(textAlign = TextAlign.Start), colW, style)
        val capW = capLayout.getLineRight(0)
        // the line is as tall as a plain one, so the letter is measured by its size
        val capSize = letter.spans.maxOfOrNull { it.fmt.sizeRel } ?: 1f
        val capH = with(density) { (baseSp * letter.scale * capSize).sp.toPx() } * CAP_HEIGHT
        val body = block.slice(cut)
        val book = style.bookStyles
        val indent = ((if (book) block.box.indent else block.indent) * 1.4f + (if (book) block.box.leftEm else 0f)) * em
        val right = if (book) block.box.rightEm * em else 0f
        val gap = 0.2f * em
        val width = colW - indent - right - capW - gap
        if (width < 8 * em) return null
        val bodyLayout = measure(body, body.textStyle(style, baseSp), width, style)
        if (bodyLayout.lineCount < 2) return null
        val lineHeight = bodyLayout.getLineBottom(0) - bodyLayout.getLineTop(0)
        val sunk = ceil(capH * DROP_CAP_FILL / lineHeight).toInt().coerceIn(2, 4)
        val lines = min(sunk, bodyLayout.lineCount)
        val rest = if (bodyLayout.lineCount > lines) body.slice(bodyLayout.getLineEnd(lines - 1)) else null
        val used = bodyLayout.getLineBottom(lines - 1)
        // the letter stands on the baseline of the last short line, and never above the top of the group
        val baseline = max(bodyLayout.getLineBaseline(lines - 1), capH)
        val dy = baseline - capLayout.getLineBaseline(0)
        // the letter may hang a little below the last short line; more than half a line of it makes the group taller
        val height = if (baseline <= used + 0.5f * lineHeight) used else baseline
        val group = FloatGroup(-1, gap, height, listOf(FloatText(body, bodyLayout, indent, width, 0f, 0, lines)))
        val (before, after) = spacing(block)
        return Laid(block, null, indent, capW, height, before, after, false, float = group, cap = CapLaid(letter, capLayout, capW, dy)) to rest
    }

    // 1. Measure every block at the width it will have
    val laid = ArrayList<Laid>(blocks.size)
    var next = 0
    while (next < blocks.size) {
        val block = blocks[next]
        checkActive()
        if (block is TextBlock && block.dropLength > 0) {
            val dropped = dropCap(block)
            if (dropped != null) {
                laid += dropped.first
                val rest = dropped.second
                if (rest != null) blocks[next] = rest else next++
                continue
            }
            // not sunk after all: the letter stays on its line at the plain size
            blocks[next] = block.withoutDropCap(style.bookStyles)
            continue
        }
        if (block is ImageBlock && block.side != 0) {
            val group = floating(next)
            if (group != null) {
                laid += group.first
                next += group.second
                continue
            }
        }
        laid += when (block) {
            is TextBlock -> {
                val book = style.bookStyles
                val indented = (if (book) block.box.indent else block.indent) * 1.4f + (if (book) block.box.leftEm else 0f)
                val indent = if (stacked) 0f else indented * em
                val right = if (book && !stacked) block.box.rightEm * em else 0f
                val width = (colW - indent - right).coerceAtLeast(48f)
                val layout = measure(block, block.textStyle(style, baseSp), width, style)
                val (before, after) = spacing(block)
                Laid(block, layout, indent, 0f, 0f, before, after, block.kind == Kind.Heading, right)
            }

            is ImageBlock -> {
                val (w, h) = pictureSize(block)
                // the frame is turned, so the room it gives is the picture's height along the line and its width across
                val (along, across) = if (turned) h to w else w to h
                Laid(block, null, 0f, along, across, 0.3f * em, 0.6f * em, false)
            }

            is TableBlock -> {
                val laidTable = table(block)
                Laid(block, null, 0f, laidTable.width, 0f, 0.4f * em, paraGap, false, table = laidTable)
            }

            RuleBlock -> Laid(block, null, 0f, colW, 1f, 0.8f * em, 0.8f * em, false)

            BreakBlock -> Laid(block, null, 0f, 0f, 0f, 0f, 0f, false)
        }
        next++
    }

    // 2. Pour them into columns
    val columns = ArrayList<List<Piece>>()
    var current = ArrayList<Piece>()
    var y = 0f
    var previousAfter = 0f
    fun nextColumn() {
        columns += current
        current = ArrayList()
        y = 0f
    }

    fun followHeight(index: Int): Float {
        val next = laid.getOrNull(index + 1) ?: return 0f
        val l = next.layout
        return next.before + when {
            l != null -> l.getLineBottom(min(2, l.lineCount) - 1)
            else -> next.imageH
        }
    }

    for ((index, item) in laid.withIndex()) {
        checkActive()
        if (item.block === BreakBlock) {
            // the next block starts a new screen
            if (current.isNotEmpty()) nextColumn()
            if (columns.isNotEmpty()) while (columns.size % perScreen != 0) columns += emptyList<Piece>()
            previousAfter = 0f
            continue
        }
        val table = item.table
        if (table != null) {
            var first = true
            var r = 0
            while (r < table.rows.size) {
                val end = table.groupEnd(r)
                val groupH = table.height(r, end)
                fun lead() = if (first) max(previousAfter, item.before) else 0f
                val tall = groupH > colH && end == r + 1
                if (tall) {
                    // a row taller than a screen is cut between lines, each part carrying on in the next column; a picture
                    // stays whole, beside the first lines or after the text
                    val row = table.rows[r]
                    val from = IntArray(row.cells.size)
                    val shown = IntArray(row.cells.size)
                    fun lineCount(i: Int) = row.cells[i].layout?.lineCount ?: 0
                    fun beside(i: Int) = row.cells[i].textX > 0f
                    fun left(i: Int) = from[i] < lineCount(i) || shown[i] < row.cells[i].pictures.size
                    fun need(i: Int): Float {
                        val cell = row.cells[i]
                        val l = cell.layout
                        if (l != null && from[i] < l.lineCount) {
                            val line = l.getLineBottom(from[i]) - l.getLineTop(from[i])
                            return if (beside(i) && shown[i] == 0) max(line, cell.pictures.firstOrNull()?.h ?: 0f) else line
                        }
                        return cell.pictures.getOrNull(shown[i])?.h ?: 0f
                    }
                    var started = false
                    while (row.cells.indices.any(::left)) {
                        val pending = row.cells.indices.filter(::left)
                        val needed = pending.maxOf(::need)
                        var at = if (current.isEmpty()) 0f else y + (if (first && !started) lead() else 0f)
                        if (colH - at - 2 * table.padY < needed && current.isNotEmpty()) {
                            nextColumn()
                            at = 0f
                        }
                        val room = colH - at - 2 * table.padY
                        if ((first && !started) || current.isEmpty()) current += RulePiece(0f, at, table.width)
                        var used = 0f
                        for (i in pending) {
                            val cell = row.cells[i]
                            val l = cell.layout
                            val cellX = cell.x + table.padX
                            var part = 0f
                            if (beside(i) && shown[i] == 0) {
                                val p = cell.pictures.first()
                                current += ImagePiece(p.image, cellX + p.x, at + table.padY, p.w, p.h)
                                shown[i] = 1
                                part = p.h
                            }
                            if (l != null && cell.block != null && from[i] < l.lineCount) {
                                val top = l.getLineTop(from[i])
                                var to = from[i]
                                while (to < l.lineCount && l.getLineBottom(to) - top <= room) to++
                                if (to == from[i]) to++
                                val text = l.getLineBottom(to - 1) - top
                                part = max(part, text)
                                val piece = TextPiece(
                                    block = cell.block,
                                    layout = l,
                                    x = cellX + cell.textX,
                                    y = at + table.padY,
                                    w = cell.textW,
                                    h = text,
                                    top = top,
                                    charFrom = l.getLineStart(from[i]),
                                    charTo = l.getLineEnd(to - 1),
                                )
                                current += piece
                                current += inlinePieces(piece)
                                from[i] = to
                            }
                            // once the text is done the pictures follow it, as many as fit in what is left
                            var flow = part
                            while (!beside(i) && from[i] >= lineCount(i) && shown[i] < cell.pictures.size) {
                                val p = cell.pictures[shown[i]]
                                val above = if (flow > 0f) 0.4f * em else 0f
                                if (flow > 0f && flow + above + p.h > room) break
                                current += ImagePiece(p.image, cellX + p.x, at + table.padY + flow + above, p.w, p.h)
                                flow += above + p.h
                                shown[i]++
                            }
                            used = max(used, flow)
                        }
                        val bottom = at + used + 2 * table.padY
                        current += RulePiece(0f, bottom, table.width)
                        y = bottom
                        started = true
                        if (row.cells.indices.any(::left)) nextColumn()
                    }
                } else {
                    if (y + (if (current.isEmpty()) 0f else lead()) + groupH > colH && current.isNotEmpty()) nextColumn()
                    val at = if (current.isEmpty()) 0f else y + lead()
                    if (first || current.isEmpty()) current += RulePiece(0f, at, table.width)
                    var rowTop = at
                    for (i in r until end) {
                        val row = table.rows[i]
                        for (cell in row.cells) {
                            val x = cell.x + table.padX
                            val layout = cell.layout
                            if (layout != null && cell.block != null) {
                                val piece = TextPiece(
                                    block = cell.block,
                                    layout = layout,
                                    x = x + cell.textX,
                                    y = rowTop + table.padY,
                                    w = cell.textW,
                                    h = layout.size.height.toFloat(),
                                    top = 0f,
                                    charFrom = 0,
                                    charTo = layout.getLineEnd(layout.lineCount - 1),
                                )
                                current += piece
                                current += inlinePieces(piece)
                            }
                            for (p in cell.pictures) {
                                current += ImagePiece(p.image, x + p.x, rowTop + table.padY + p.y, p.w, p.h)
                            }
                        }
                        rowTop += row.height
                        // the line under a row stops where a cell goes on down through it
                        val through = BooleanArray(table.columnX.size - 1)
                        for (j in r..i) for (cell in table.rows[j].cells) {
                            if (j + cell.rows - 1 > i) for (c in cell.column until cell.column + cell.columns) through[c] = true
                        }
                        var c = 0
                        while (c < through.size) {
                            if (through[c]) {
                                c++
                                continue
                            }
                            val startColumn = c
                            while (c < through.size && !through[c]) c++
                            current += RulePiece(table.columnX[startColumn], rowTop, table.columnX[c] - table.columnX[startColumn])
                        }
                    }
                    y = rowTop
                }
                first = false
                r = end
            }
            previousAfter = item.after
            continue
        }
        val group = item.float
        if (group != null) {
            val spacing = if (current.isEmpty()) 0f else max(previousAfter, item.before)
            if (y + spacing + group.height > colH && current.isNotEmpty()) nextColumn()
            val at = if (current.isEmpty()) 0f else y + max(previousAfter, item.before)
            val cap = item.cap
            if (cap != null) {
                val piece = TextPiece(
                    block = cap.block,
                    layout = cap.layout,
                    x = group.texts[0].x,
                    y = at + cap.dy,
                    w = cap.w,
                    h = cap.layout.size.height.toFloat(),
                    top = 0f,
                    charFrom = 0,
                    charTo = cap.layout.getLineEnd(cap.layout.lineCount - 1),
                )
                current += piece
            } else {
                val picture = item.block as ImageBlock
                current += ImagePiece(picture, if (group.side < 0) 0f else colW - item.imageW, at, item.imageW, min(item.imageH, colH))
            }
            val shift = if (group.side < 0) item.imageW + group.gap else 0f
            for (t in group.texts) {
                val top = t.layout.getLineTop(t.fromLine)
                val piece = TextPiece(
                    block = t.block,
                    layout = t.layout,
                    x = t.x + shift,
                    y = at + t.y,
                    w = t.width,
                    h = t.layout.getLineBottom(t.toLine - 1) - top,
                    top = top,
                    charFrom = t.layout.getLineStart(t.fromLine),
                    charTo = t.layout.getLineEnd(t.toLine - 1),
                )
                current += piece
                current += inlinePieces(piece)
            }
            y = at + group.height
            // the rest of a paragraph below the picture follows straight on, with no paragraph gap
            val goesOn = (laid.getOrNull(index + 1)?.block as? TextBlock)?.continued == true
            previousAfter = if (goesOn) 0f else item.after
            continue
        }
        val layout = item.layout
        if (layout == null) {
            val spacing = if (current.isEmpty()) 0f else max(previousAfter, item.before)
            if (y + spacing + item.imageH > colH && current.isNotEmpty()) nextColumn()
            val at = if (current.isEmpty()) 0f else y + max(previousAfter, item.before)
            val x = (colW - item.imageW) / 2f
            current += when (val b = item.block) {
                is ImageBlock -> ImagePiece(b, x, at, item.imageW, min(item.imageH, colH))
                else -> RulePiece(0f, at, colW)
            }
            y = at + item.imageH
            previousAfter = item.after
            continue
        }

        val block = item.block as TextBlock
        val lines = layout.lineCount
        var line = 0
        while (line < lines) {
            val spacing = if (current.isEmpty() || line > 0) 0f else max(previousAfter, item.before)
            val room = colH - y - spacing
            val firstTop = layout.getLineTop(line)
            var end = line
            while (end < lines && layout.getLineBottom(end) - firstTop <= room + 0.5f) end++
            var fit = end - line
            val left = lines - end
            if (fit > 0 && left > 0) {
                // orphans and widows: a lone line is not left at the foot of a column or carried to the top of the
                // next
                if (line == 0 && fit < 2 && current.isNotEmpty()) fit = 0
                else if (left == 1 && fit >= 3) fit -= 1
            }
            if (fit == lines - line && item.keepWithNext && current.isNotEmpty()) {
                // A heading that would end a column goes to the next one, with its text
                val need = layout.getLineBottom(lines - 1) + followHeight(index)
                if (need > room) fit = 0
            }
            if (fit == 0) {
                if (current.isEmpty()) fit = 1 else {
                    nextColumn()
                    continue
                }
            }
            val last = line + fit - 1
            val at = y + spacing
            val height = layout.getLineBottom(last) - firstTop
            val piece = TextPiece(
                block = block,
                layout = layout,
                x = item.indentPx,
                y = at,
                w = colW - item.indentPx - item.rightPx,
                h = height,
                top = firstTop,
                charFrom = layout.getLineStart(line),
                charTo = layout.getLineEnd(last),
            )
            current += piece
            current += inlinePieces(piece)
            y = at + height
            line += fit
            if (line < lines) nextColumn()
        }
        previousAfter = item.after
    }
    if (current.isNotEmpty() || columns.isEmpty()) columns += current

    // 3. Group columns into screens and give every piece its place on its screen
    val screens = ArrayList<List<Piece>>()
    var c = 0
    while (c < columns.size) {
        val pieces = ArrayList<Piece>()
        for (i in 0 until perScreen) {
            val col = columns.getOrNull(c + i) ?: break
            if (stacked) {
                val total = perScreen * colW + (perScreen - 1) * stackGap
                val dx = (widthPx - total) / 2f + (perScreen - 1 - i) * (colW + stackGap)
                for (p in col) pieces += p.moved(dx, top)
            } else if (turned) {
                // vertical writing starts at the right: the first page of a spread is the right one
                val pageX = side + (n - 1 - i) * (pageW + gap)
                for (p in col) pieces += p.turnedOnto(pageX, top, pageW, ::uprightOf)
            } else {
                val dx = side + i * (colW + gap)
                for (p in col) pieces += p.moved(dx, top)
            }
        }
        screens += pieces
        c += perScreen
    }
    return BookLayout(screens, vertical)
}

private fun Piece.moved(dx: Float, dy: Float): Piece = when (this) {
    is TextPiece -> TextPiece(block, layout, x + dx, y + dy, w, h, top, charFrom, charTo)
    is ImagePiece -> ImagePiece(image, x + dx, y + dy, w, h)
    is RulePiece -> RulePiece(x + dx, y + dy, length)
}

private const val VERTICAL_END_GAP_DP = 18

// the steps of upright text along a line, in ems: from one letter to the next, across a space and across punctuation
private const val LETTER_STEP = 1.05f
private const val WORD_GAP_STEP = 2.1f
private const val PUNCTUATION_STEP = 0.6f
private const val TRAILING_PUNCTUATION = ".,;:!?"

// a piece of a frame put onto its page of a vertical screen, turned a quarter turn
private fun Piece.turnedOnto(pageX: Float, pageY: Float, pageW: Float, upright: (TextPiece) -> Upright?): Piece = when (this) {
    is TextPiece -> {
        val b = turnedBox(x, y, w, h, pageX, pageY, pageW)
        TextPiece(block, layout, b.x, b.y, b.w, b.h, top, charFrom, charTo, turned = true, upright = upright(this))
    }
    is ImagePiece -> {
        val b = turnedBox(x, y, w, h, pageX, pageY, pageW)
        ImagePiece(image, b.x, b.y, b.w, b.h)
    }
    is RulePiece -> {
        val b = turnedBox(x, y, length, 1f, pageX, pageY, pageW)
        RulePiece(b.x, b.y, length, vertical = true)
    }
}

private const val DEFAULT_PARAGRAPH_GAP = 0.6f

private val WHITESPACE = Regex("\\s+")
