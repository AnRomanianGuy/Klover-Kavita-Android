package com.romanianguy.klover.ui.reader.book

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntSize
import org.jsoup.Jsoup

data class BookStyle(
    val columns: Int,
    // with two columns the gap between them is twice this
    val sidePadDp: Int,
    val topPadDp: Int,
    val bottomPadDp: Int,
    val fontSizeDp: Int,
    val background: Color,
    val text: Color,
    val link: Color,
    val selection: Color,
    val fontFamily: FontFamily = FontFamily.Serif,
    val lineHeight: Float = 1.6f,
    val justify: Boolean = true,
    val tapEdge: Float = 0.25f,
    val paragraphGap: Float? = null,
    val indent: Boolean = false,
    val hyphenate: Boolean = true,
    // use the book's own margins, indents and colours
    val bookStyles: Boolean = true,
)

data class BookStart(val fraction: Float)

data class BookLink(val section: Int?, val url: String?)

internal data class Fmt(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strike: Boolean = false,
    val mono: Boolean = false,
    val baseline: Int = 0,
    val sizeRel: Float = 1f,
    val link: BookLink? = null,
    val color: Color? = null,
    // in em
    val spacing: Float = 0f,
    // a picture in the line of text (the span covers one placeholder character)
    val image: InlineImage? = null,
    // a font the book brought along (lower case name)
    val font: String? = null,
)

// a small picture inside a line of text; sizes are in em
internal data class InlineImage(val src: String, val alt: String, val widthEm: Float?, val heightEm: Float?)

// a font from the book's @font-face (TrueType or OpenType only)
internal data class EmbeddedFont(val family: String, val src: String, val bold: Boolean, val italic: Boolean)

// stands in for an inline picture in the text
internal const val PICTURE_CHAR = '\uFFFC'

internal class Span(val start: Int, val end: Int, val fmt: Fmt)

internal enum class Kind { Para, Heading, ListItem, Pre }

internal enum class Align { Start, Center, End, Justify }

internal sealed interface BookBlock

// margins and indents the book's CSS asks for, in em
internal data class BookBox(
    val indent: Int = 0,
    val leftEm: Float = 0f,
    val rightEm: Float = 0f,
    val firstEm: Float? = null,
    val beforeEm: Float? = null,
    val afterEm: Float? = null,
)

internal data class TextBlock(
    val text: String,
    val spans: List<Span>,
    val kind: Kind,
    val scale: Float,
    val indent: Int,
    val align: Align?,
    val hang: Float,
    val speechStart: Int,
    val box: BookBox = BookBox(indent = indent),
    // the rest of a paragraph below a floated picture: no first-line indent
    val continued: Boolean = false,
) : BookBlock

// the block from character [from] on (what goes on below a floated picture)
internal fun TextBlock.slice(from: Int): TextBlock {
    var cut = from.coerceIn(0, text.length)
    // skip the space the line broke on
    while (cut < text.length && text[cut] == ' ') cut++
    val kept = spans.mapNotNull { sp ->
        if (sp.end <= cut) null else Span(maxOf(sp.start, cut) - cut, sp.end - cut, sp.fmt)
    }
    return copy(
        text = text.substring(cut),
        spans = kept,
        speechStart = speechStart + cut,
        box = box.copy(firstEm = 0f, beforeEm = 0f),
        hang = 0f,
        continued = true,
    )
}

internal class ImageBlock(
    val src: String,
    val alt: String,
    // inline SVG markup (no file to fetch)
    val svg: String? = null,
    val natural: IntSize? = null,
    // size the book asks for: a share of the column, or dp
    val widthShare: Float? = null,
    val widthDp: Float? = null,
    val heightDp: Float? = null,
    // -1 floats left, 1 floats right, 0 stands on its own
    val side: Int = 0,
) : BookBlock

internal object RuleBlock : BookBlock

// the next block starts a new screen
internal object BreakBlock : BookBlock

internal class TableCell(val block: TextBlock?, val span: Int, val header: Boolean)

internal class TableBlock(val rows: List<List<TableCell>>) : BookBlock

internal class BookModel(val blocks: List<BookBlock>, val speech: String, val fonts: List<EmbeddedFont> = emptyList()) {
    // all picture files in the section, inline ones too
    val images: List<String> = pictureSources(blocks)
}

private fun pictureSources(blocks: List<BookBlock>): List<String> {
    val out = ArrayList<String>()

    fun inline(b: TextBlock) {
        for (sp in b.spans) sp.fmt.image?.let { out.add(it.src) }
    }
    for (b in blocks) when (b) {
        is ImageBlock -> if (b.svg == null) out.add(b.src)
        is TextBlock -> inline(b)
        is TableBlock -> b.rows.forEach { row -> row.forEach { c -> c.block?.let(::inline) } }
        else -> Unit
    }
    return out.distinct()
}
