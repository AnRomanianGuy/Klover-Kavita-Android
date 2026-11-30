package com.romanianguy.klover.ui.reader.book

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntSize
import com.romanianguy.klover.data.prefs.VerticalEnglish
import com.romanianguy.klover.data.prefs.VerticalText

data class BookStyle(
    val columns: Int,
    val sidePadDp: Int,
    val topPadDp: Int,
    val bottomPadDp: Int,
    val fontSizeDp: Int,
    val background: Color,
    val text: Color,
    val link: Color,
    val selection: Color,
    val word: Color,
    val fontFamily: FontFamily = FontFamily.Serif,
    val lineHeight: Float = 1.6f,
    val fontWeight: Int = 400,
    // extra space between letters, in ems
    val letterSpacing: Float = 0f,
    // extra space added to each space between words, in ems
    val wordSpacing: Float = 0f,
    val justify: Boolean = true,
    val tapEdge: Float = 0.25f,
    val paragraphGap: Float? = null,
    val indent: Boolean = false,
    val hyphenate: Boolean = true,
    // use the book's own margins, indents and colours
    val bookStyles: Boolean = true,
    val vertical: VerticalText = VerticalText.Off,
    val verticalEnglish: VerticalEnglish = VerticalEnglish.Letters,
)

data class BookStart(val fraction: Float, val speech: Int = -1)

// section is where a link inside the book goes, anchor the id it points at, note whether it looks like a footnote mark
data class BookLink(val section: Int?, val url: String?, val anchor: String? = null, val note: Boolean = false)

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
    val spacing: Float = 0f,
    val image: InlineImage? = null,
    val font: String? = null,
    // the small reading set beside the characters of this stretch (ruby), drawn in vertical text
    val ruby: String? = null,
)

internal data class InlineImage(val src: String, val alt: String, val widthEm: Float?, val heightEm: Float?)

internal data class EmbeddedFont(val family: String, val src: String, val bold: Boolean, val italic: Boolean)

internal const val PICTURE_CHAR = '\uFFFC'

internal class Span(val start: Int, val end: Int, val fmt: Fmt)

internal enum class Kind { Para, Heading, ListItem, Pre }

internal enum class Align { Start, Center, End, Justify }

internal sealed interface BookBlock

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
    // where the element this text came from stands in the page, in the form Kavita keeps a place in (see BookScroll)
    val path: String? = null,
    // how many characters at the start are a drop cap, a big first letter the book floats left so the lines beside it run
    // short (0 for none)
    val dropLength: Int = 0,
) : BookBlock

internal fun TextBlock.slice(from: Int): TextBlock {
    var cut = from.coerceIn(0, text.length)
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
        dropLength = 0,
    )
}

internal class ImageBlock(
    val src: String,
    val alt: String,
    // inline SVG markup (no file to fetch)
    val svg: String? = null,
    val natural: IntSize? = null,
    val widthShare: Float? = null,
    val widthDp: Float? = null,
    val heightDp: Float? = null,
    // -1 floats left, 1 floats right, 0 stands on its own
    val side: Int = 0,
) : BookBlock

internal object RuleBlock : BookBlock

internal object BreakBlock : BookBlock

// rows counts the cell's own row and those it reaches down into; pictures in the cell come after its text
internal class TableCell(
    val block: TextBlock?,
    val span: Int,
    val header: Boolean,
    val rows: Int = 1,
    val images: List<ImageBlock> = emptyList(),
)

internal class TableBlock(val rows: List<List<TableCell>>) : BookBlock

internal class BookModel(
    val blocks: List<BookBlock>,
    val speech: String,
    val fonts: List<EmbeddedFont> = emptyList(),
    // text of the short blocks that have an id, which is what a footnote mark points at
    val notes: Map<String, String> = emptyMap(),
    // the section asks for vertical writing in its own CSS
    val vertical: Boolean = false,
) {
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
        is TableBlock -> b.rows.forEach { row ->
            row.forEach { c ->
                c.block?.let(::inline)
                c.images.forEach { if (it.svg == null) out.add(it.src) }
            }
        }
        else -> Unit
    }
    return out.distinct()
}
