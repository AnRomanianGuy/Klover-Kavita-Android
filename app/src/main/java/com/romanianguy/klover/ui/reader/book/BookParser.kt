package com.romanianguy.klover.ui.reader.book

import androidx.compose.ui.unit.IntSize
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

private val SKIPPED = setOf(
    "script",
    "style",
    "head",
    "noscript",
    "title",
    "meta",
    "link",
    "template",
    "audio",
    "video",
    "canvas",
    "object",
    "iframe",
    // ruby: the small reading is kept by the ruby element itself, not walked as text
    "rt",
    "rp",
)

private val BLOCKS = setOf(
    "p", "div", "section", "article", "aside", "header", "footer", "nav", "main", "figure", "figcaption", "blockquote",
    "h1", "h2", "h3", "h4", "h5", "h6", "ul", "ol", "li", "dl", "dt", "dd", "caption", "pre", "address", "details", "summary",
    "form", "fieldset", "center", "tr", "td", "th", "thead", "tbody", "tfoot",
)

private val HEADING_SCALE = mapOf("h1" to 1.6f, "h2" to 1.4f, "h3" to 1.2f, "h4" to 1.1f, "h5" to 1.0f, "h6" to 0.9f)

private enum class ListKind { Decimal, LowerAlpha, UpperAlpha, LowerRoman, UpperRoman, Disc, Circle, Square, None }

private class ListState(var next: Int, val kind: ListKind, val depth: Int)

private enum class Transform { None, Upper, Lower, Capitalize }

// 0 = collapse white space, 1 = keep it as it is, 2 = keep the line breaks only
private const val WHITE_COLLAPSE = 0
private const val WHITE_PRE = 1
private const val WHITE_LINES = 2

// a margin wider than this only pushes the text off the page
private const val MAX_SIDE_EM = 12f

private data class Ctx(
    val fmt: Fmt = Fmt(),
    val kind: Kind = Kind.Para,
    val scale: Float = 1f,
    val indent: Int = 0,
    val indentBook: Int = 0,
    val leftEm: Float = 0f,
    val rightEm: Float = 0f,
    val firstEm: Float? = null,
    val align: Align? = null,
    val white: Int = WHITE_COLLAPSE,
    val hang: Float = 0f,
    val transform: Transform = Transform.None,
    val smallCaps: Boolean = false,
)

internal fun parseBookSection(html: String): BookModel {
    val doc = Jsoup.parseBodyFragment(html)
    val css = BookCss.parse(doc.select("style").joinToString("\n") { it.data() })
    val parsed = SectionParser(css.cascade(doc.body()), css.fonts).parse(doc.body())
    return BookModel(parsed.blocks, parsed.speech, parsed.fonts, noteTargets(doc.body()), asksForVertical(html))
}

private val VERTICAL_WRITING = Regex("writing-mode\\s*:\\s*vertical-(rl|lr)", RegexOption.IGNORE_CASE)

// vertical writing is asked for in the book's CSS, where an old reader's prefixed property counts too
internal fun asksForVertical(html: String): Boolean = VERTICAL_WRITING.containsMatchIn(html)

private const val MAX_NOTES = 400
private const val MAX_CELL_PICTURES = 6
private const val MAX_NOTE_CHARS = 900
private val NOTE_TAGS = setOf("aside", "li", "p", "div", "section", "span", "dd", "blockquote", "td")

// the text a footnote mark can open: short blocks with an id, or the block round an empty anchor with one
internal fun noteTargets(body: Element): Map<String, String> {
    val out = LinkedHashMap<String, String>()
    for (el in body.select("[id]")) {
        if (out.size >= MAX_NOTES) break
        var holder: Element? = el
        if (el.tagName() == "a" || el.text().isBlank()) holder = el.parent()
        if (holder == null || holder.tagName() !in NOTE_TAGS) continue
        val text = holder.text().trim()
        if (text.isNotEmpty() && text.length <= MAX_NOTE_CHARS) out.putIfAbsent(el.id(), text)
    }
    return out
}

// the note an id names in a section that is not the one on show
internal fun noteIn(html: String, id: String): String? = noteTargets(Jsoup.parseBodyFragment(html).body())[id]

fun sectionTextLength(html: String): Int = parseBookSection(html).speech.length

private class SectionParser(private val styles: BookCss.Cascade, private val fonts: List<EmbeddedFont> = emptyList()) {
    private val blocks = ArrayList<BookBlock>()
    private val buf = StringBuilder()
    private val spans = ArrayList<Span>()
    private var open: Ctx? = null
    private var openBox = BookBox()

    private var marker: String? = null
    private val lists = ArrayList<ListState>()

    private var before: Float? = null
    private var after: Float? = null
    private var pendingBefore: Float? = null
    private var svgCount = 0

    private var firstLetter: Ctx? = null

    // the first letter being gathered is a drop cap, and how long the drop cap of the block being gathered is
    private var firstLetterDrop = false
    private var openDrop = 0

    private val paths = PathMaker()

    // the element whose text opened the block being gathered
    private var owner: Element? = null

    fun parse(body: Element): BookModel {
        walkChildren(body, ctxOf(body, "body", Ctx(), isBlock = true))
        flush()
        return finish()
    }

    fun fragment(el: Element, ctx: Ctx): List<BookBlock> {
        walkChildren(el, ctx)
        flush()
        return blocks
    }

    private fun finish(): BookModel {
        val out = ArrayList<BookBlock>(blocks.size)
        val speech = StringBuilder()

        fun place(b: TextBlock): TextBlock {
            if (speech.isNotEmpty()) speech.append('\n')
            val placed = b.copy(speechStart = speech.length)
            // read aloud, an inline picture is just a space (same length, so positions match)
            speech.append(b.text.replace(PICTURE_CHAR, ' '))
            return placed
        }
        for (b in blocks) {
            when (b) {
                is TextBlock -> out += place(b)
                is TableBlock -> out += TableBlock(
                    b.rows.map { row -> row.map { c -> c.block?.let { TableCell(place(it), c.span, c.header, c.rows, c.images) } ?: c } },
                )
                else -> out += b
            }
        }
        return BookModel(out, speech.toString(), fonts)
    }

    private fun add(block: BookBlock) {
        if (block !is TextBlock) pendingBefore = null
        blocks += block
    }

    private fun walkChildren(el: Node, ctx: Ctx) {
        for (child in el.childNodes()) walk(child, ctx)
    }

    private fun walk(node: Node, ctx: Ctx) {
        when (node) {
            is TextNode -> {
                if (open == null && buf.isEmpty()) owner = node.parent() as? Element
                append(node.wholeText, ctx)
            }
            is Element -> element(node, ctx)
            else -> Unit
        }
    }

    private fun element(el: Element, parent: Ctx) {
        val tag = el.normalName()
        if (tag in SKIPPED) return
        val decl = styles.resolve(el)
        if (decl["display"] == "none" || decl["visibility"] == "hidden" || el.hasAttr("hidden")) return

        when (tag) {
            "br" -> {
                if (open != null || buf.isNotEmpty()) appendRaw("\n", parent)
                return
            }

            "img" -> {
                if (!inlineImage(el, decl, parent)) {
                    flush()
                    image(el, decl)
                }
                return
            }

            "svg" -> {
                flush()
                svg(el)
                return
            }

            "ruby" -> {
                ruby(el, ctxOf(el, tag, parent, false, decl))
                return
            }

            "hr" -> {
                flush()
                add(RuleBlock)
                return
            }

            "table" -> {
                table(el, parent)
                return
            }
        }

        val display = decl["display"]
        val isBlock = (tag in BLOCKS && display != "inline" && display != "inline-block") ||
            display == "block" || display == "list-item"
        if (isBlock && breaks(decl, "before")) pageBreak()
        var ctx = ctxOf(el, tag, parent, isBlock, decl)

        fun kids(c: Ctx) {
            if (isBlock && tag !in CONTAINERS) {
                styles.resolvePseudo(el, "first-letter")?.let { d ->
                    val own = ctxOf(el, "span", c, false, d)
                    // floated left (or asked for with initial-letter) it is a drop cap and may be bigger than a line
                    val drop = d["float"]?.trim()?.lowercase() == "left" || d.containsKey("initial-letter")
                    val size = if (drop && own.fmt.sizeRel < MIN_DROP_CAP) MIN_DROP_CAP else own.fmt.sizeRel
                    firstLetterDrop = drop
                    firstLetter = own.copy(fmt = own.fmt.copy(sizeRel = size.coerceAtMost(if (drop) MAX_DROP_CAP else MAX_INITIAL)))
                }
            }
            generated(el, "before", c)
            walkChildren(el, c)
            generated(el, "after", c)
        }

        val savedBefore = before
        val savedAfter = after
        var container: Pair<Float?, Float?>? = null
        if (isBlock) {
            val (top, bottom) = verticalMargins(decl, ctx.scale)
            if (tag in CONTAINERS) {
                // a container's top space goes to its first block, its bottom space to its last
                container = top to bottom
                if (top != null) pendingBefore = maxOf(pendingBefore ?: 0f, top)
                before = null
                after = null
            } else {
                before = top
                after = bottom
            }
        }

        when {
            tag == "ul" || tag == "ol" -> {
                flush()
                val depth = lists.size
                val kind = listKind(tag, el, decl, depth)
                lists += ListState(if (tag == "ol") (el.attr("start").toIntOrNull() ?: 1) else 0, kind, depth)
                walkChildren(el, ctx.copy(indent = ctx.indent + 1, indentBook = ctx.indentBook + 1))
                lists.removeAt(lists.lastIndex)
                flush()
            }

            tag == "li" -> {
                flush()
                val state = lists.lastOrNull()
                val kind = decl["list-style-type"]?.let(::kindOf) ?: state?.kind ?: ListKind.Disc
                val number = state?.next ?: 0
                if (state != null && state.kind.numbered) state.next = number + 1
                val text = markerFor(kind, number)
                marker = text
                ctx = ctx.copy(
                    kind = Kind.ListItem,
                    hang = when {
                        text == null -> 0f
                        kind.numbered -> 0.65f * text.length
                        else -> 0.95f
                    },
                )
                kids(ctx)
                flush()
                marker = null
            }

            tag == "a" -> {
                val link = linkOf(el)
                kids(if (link != null) ctx.copy(fmt = ctx.fmt.copy(link = link)) else ctx)
            }

            tag == "blockquote" -> {
                flush()
                val sideways = decl.keys.any { it.startsWith("margin-left") || it.startsWith("padding-left") }
                kids(ctx.copy(indent = ctx.indent + 1, indentBook = ctx.indentBook + if (sideways) 0 else 1))
                flush()
            }

            isBlock -> {
                flush()
                kids(ctx)
                flush()
            }

            else -> kids(ctx)
        }

        if (isBlock) {
            container?.second?.let { bottom -> bumpAfter(bottom) }
            before = savedBefore
            after = savedAfter
            if (breaks(decl, "after")) pageBreak()
        }
    }

    private fun generated(el: Element, name: String, ctx: Ctx) {
        val decl = styles.resolvePseudo(el, name) ?: return
        if (decl["display"] == "none") return
        val text = decl["content"]?.let { cssContent(it, el) } ?: return
        val own = ctxOf(el, "span", ctx, false, decl)
        if (decl["display"] == "block") {
            flush()
            append(text, own)
            flush()
        } else {
            append(text, own)
        }
    }

    private fun initialLength(text: String): Int {
        var i = 0
        while (i < text.length && text[i] in OPENING_MARKS) i++
        if (i >= text.length || !text[i].isLetterOrDigit()) return 0
        return i + Character.charCount(text.codePointAt(i))
    }

    private fun breaks(decl: Map<String, String>, side: String): Boolean {
        val v = decl["page-break-$side"] ?: decl["break-$side"] ?: return false
        return v == "always" || v == "page" || v == "left" || v == "right" || v == "recto" || v == "verso"
    }

    private fun pageBreak() {
        flush()
        if (blocks.isNotEmpty() && blocks.last() !is BreakBlock) blocks += BreakBlock
    }

    private fun bumpAfter(em: Float) {
        val last = blocks.lastOrNull() as? TextBlock ?: return
        blocks[blocks.lastIndex] = last.copy(box = last.box.copy(afterEm = maxOf(last.box.afterEm ?: 0f, em)))
    }

    private fun verticalMargins(decl: Map<String, String>, scale: Float): Pair<Float?, Float?> {
        val top = decl["margin-top"]?.let(::lengthEm)?.let { it * scale }
        val bottom = decl["margin-bottom"]?.let(::lengthEm)?.let { it * scale }
        return top?.coerceAtLeast(0f) to bottom?.coerceAtLeast(0f)
    }

    private fun ctxOf(el: Element, tag: String, parent: Ctx, isBlock: Boolean, decl: Map<String, String> = styles.resolve(el)): Ctx {
        var f = parent.fmt
        var scale = parent.scale
        var kind = parent.kind
        var white = parent.white
        var align = parent.align
        var transform = parent.transform
        var smallCaps = parent.smallCaps
        var firstEm = parent.firstEm

        when (tag) {
            "b", "strong", "th" -> f = f.copy(bold = true)
            "i", "em", "cite", "dfn", "var" -> f = f.copy(italic = true)
            "u", "ins" -> f = f.copy(underline = true)
            "s", "strike", "del" -> f = f.copy(strike = true)
            "code", "kbd", "samp", "tt" -> f = f.copy(mono = true)
            "sup" -> f = f.copy(baseline = 1, sizeRel = f.sizeRel * 0.75f)
            "sub" -> f = f.copy(baseline = -1, sizeRel = f.sizeRel * 0.75f)
            "small" -> f = f.copy(sizeRel = f.sizeRel * 0.85f)
            "big" -> f = f.copy(sizeRel = f.sizeRel * 1.2f)
            "pre" -> {
                f = f.copy(mono = true)
                white = WHITE_PRE
                kind = Kind.Pre
            }

            "center" -> align = Align.Center
            "h1", "h2", "h3", "h4", "h5", "h6" -> {
                f = f.copy(bold = true)
                scale *= HEADING_SCALE.getValue(tag)
                kind = Kind.Heading
            }
        }
        if (el.attr("align").equals("center", ignoreCase = true)) align = Align.Center

        decl["font-weight"]?.let { w ->
            f = f.copy(bold = w == "bold" || w == "bolder" || (w.toIntOrNull() ?: 0) >= 600)
        }
        decl["font-style"]?.let { s -> f = f.copy(italic = s == "italic" || s == "oblique") }
        (decl["text-decoration-line"] ?: decl["text-decoration"])?.let { d ->
            f = when {
                "none" in d -> f.copy(underline = false, strike = false)
                else -> f.copy(underline = f.underline || "underline" in d, strike = f.strike || "line-through" in d)
            }
        }
        decl["font-family"]?.let { family ->
            if ("mono" in family || "courier" in family) f = f.copy(mono = true)
            val own = family.split(',').map { it.trim().trim('"', '\'') }.firstOrNull { name -> fonts.any { it.family == name } }
            if (own != null) f = f.copy(font = own, mono = false)
        }
        decl["vertical-align"]?.let { v ->
            when (v) {
                "super" -> f = f.copy(baseline = 1, sizeRel = f.sizeRel * 0.75f)
                "sub" -> f = f.copy(baseline = -1, sizeRel = f.sizeRel * 0.75f)
            }
        }
        decl["font-size"]?.let(::fontFactor)?.let { factor ->
            when {
                // a heading's font-size replaces its default size instead of scaling it
                tag in HEADING_SCALE -> scale = parent.scale * factor
                isBlock -> scale *= factor
                else -> f = f.copy(sizeRel = f.sizeRel * factor)
            }
        }
        decl["color"]?.let(::cssColor)?.let { f = f.copy(color = it) }
        decl["letter-spacing"]?.let { s ->
            f = f.copy(spacing = if (s == "normal") 0f else lengthEm(s)?.coerceIn(-0.2f, 1.5f) ?: f.spacing)
        }
        decl["text-transform"]?.let { t ->
            transform = when (t) {
                "uppercase" -> Transform.Upper
                "lowercase" -> Transform.Lower
                "capitalize" -> Transform.Capitalize
                else -> Transform.None
            }
        }
        (decl["font-variant"] ?: decl["font-variant-caps"])?.let { v -> smallCaps = "small-caps" in v }
        decl["white-space"]?.let { w ->
            white = when (w) {
                "pre", "pre-wrap", "break-spaces" -> WHITE_PRE
                "pre-line" -> WHITE_LINES
                else -> WHITE_COLLAPSE
            }
        }
        decl["text-indent"]?.let { v -> lengthEm(v)?.let { firstEm = (it * scale).coerceIn(-5f, 8f) } }
        decl["text-align"]?.let { a ->
            align = when (a) {
                "center" -> Align.Center
                "right", "end" -> Align.End
                "left", "start" -> Align.Start
                "justify" -> Align.Justify
                else -> align
            }
        }

        // sizes compound with every level of nesting, so a stack of font-size rules cannot grow without end
        scale = scale.coerceIn(0.4f, 4f)
        if (f.sizeRel !in 0.3f..4f) f = f.copy(sizeRel = f.sizeRel.coerceIn(0.3f, 4f))

        var left = parent.leftEm
        var right = parent.rightEm
        if (isBlock) {
            left += ((decl["margin-left"]?.let(::lengthEm) ?: 0f) + (decl["padding-left"]?.let(::lengthEm) ?: 0f)) * scale
            right += ((decl["margin-right"]?.let(::lengthEm) ?: 0f) + (decl["padding-right"]?.let(::lengthEm) ?: 0f)) * scale
        }
        return parent.copy(
            fmt = f,
            scale = scale,
            kind = kind,
            white = white,
            align = align,
            transform = transform,
            smallCaps = smallCaps,
            firstEm = firstEm,
            leftEm = left.coerceIn(0f, MAX_SIDE_EM),
            rightEm = right.coerceIn(0f, MAX_SIDE_EM),
        )
    }

    private val ListKind.numbered: Boolean
        get() = this == ListKind.Decimal || this == ListKind.LowerAlpha || this == ListKind.UpperAlpha ||
            this == ListKind.LowerRoman || this == ListKind.UpperRoman

    private fun listKind(tag: String, el: Element, decl: Map<String, String>, depth: Int): ListKind {
        decl["list-style-type"]?.let { return kindOf(it) }
        if (tag == "ol") {
            return when (el.attr("type")) {
                "a" -> ListKind.LowerAlpha
                "A" -> ListKind.UpperAlpha
                "i" -> ListKind.LowerRoman
                "I" -> ListKind.UpperRoman
                else -> ListKind.Decimal
            }
        }
        return when (depth) {
            0 -> ListKind.Disc
            1 -> ListKind.Circle
            else -> ListKind.Square
        }
    }

    private fun kindOf(value: String) = when (value) {
        "none" -> ListKind.None
        "disc" -> ListKind.Disc
        "circle" -> ListKind.Circle
        "square" -> ListKind.Square
        "lower-alpha", "lower-latin" -> ListKind.LowerAlpha
        "upper-alpha", "upper-latin" -> ListKind.UpperAlpha
        "lower-roman" -> ListKind.LowerRoman
        "upper-roman" -> ListKind.UpperRoman
        else -> ListKind.Decimal
    }

    private fun markerFor(kind: ListKind, number: Int): String? = when (kind) {
        ListKind.None -> null
        ListKind.Disc -> "• "
        ListKind.Circle -> "◦ "
        ListKind.Square -> "▪ "
        ListKind.Decimal -> "$number. "
        ListKind.LowerAlpha -> alpha(number) + ". "
        ListKind.UpperAlpha -> alpha(number).uppercase() + ". "
        ListKind.LowerRoman -> roman(number).lowercase() + ". "
        ListKind.UpperRoman -> roman(number) + ". "
    }

    private fun alpha(n: Int): String {
        var x = n.coerceAtLeast(1)
        val out = StringBuilder()
        while (x > 0) {
            x--
            out.insert(0, 'a' + x % 26)
            x /= 26
        }
        return out.toString()
    }

    private fun roman(n: Int): String {
        var x = n.coerceIn(1, 3999)
        val out = StringBuilder()
        for ((value, text) in ROMAN) while (x >= value) {
            out.append(text)
            x -= value
        }
        return out.toString()
    }

    private fun fontFactor(value: String): Float? = when {
        value == "smaller" -> 0.85f
        value == "larger" -> 1.2f
        value == "x-small" || value == "xx-small" -> 0.7f
        value == "small" -> 0.85f
        value == "medium" -> 1f
        value == "large" -> 1.15f
        value == "x-large" -> 1.35f
        value == "xx-large" -> 1.6f
        value.endsWith("%") -> value.dropLast(1).finiteFloat()?.div(100f)
        value.endsWith("rem") -> value.dropLast(3).finiteFloat()
        value.endsWith("em") -> value.dropLast(2).finiteFloat()
        value.endsWith("px") -> value.dropLast(2).finiteFloat()?.div(16f)
        value.endsWith("pt") -> value.dropLast(2).finiteFloat()?.div(12f)
        else -> null
    }?.coerceIn(0.5f, 3f)

    private fun linkOf(a: Element): BookLink? {
        val note = looksLikeNoteMark(a)
        val part = a.attr("kavita-part").ifEmpty { a.attr("kavita-scroll-id") }.removePrefix("#").ifEmpty { null }
        a.attr("kavita-page").toIntOrNull()?.let { return BookLink(section = it, url = null, anchor = part, note = note) }
        val href = a.attr("href")
        return when {
            href.startsWith("http://", true) || href.startsWith("https://", true) -> BookLink(section = null, url = href)
            href.length > 1 && href.startsWith("#") -> BookLink(section = null, url = null, anchor = href.substring(1), note = note)
            else -> null
        }
    }

    // a footnote mark is marked up as one, sits in a superscript, or is just a number or a symbol
    private fun looksLikeNoteMark(a: Element): Boolean =
        a.attr("epub:type").contains("noteref") || a.attr("role") == "doc-noteref" ||
            a.parents().any { it.tagName() == "sup" } || NOTE_MARK.matches(a.text().trim())

    private class SizeHints(val share: Float?, val width: Float?, val height: Float?)

    private fun sizeHints(el: Element, decl: Map<String, String>): SizeHints {
        var share: Float? = null
        var width: Float? = null
        var height: Float? = null
        val asked = listOf(
            el.attr("width") to true,
            decl["width"].orEmpty() to true,
            el.attr("height") to false,
            decl["height"].orEmpty() to false,
        )
        for ((raw, isWidth) in asked) {
            val v = raw.trim().lowercase()
            if (v.isEmpty() || v == "auto") continue
            val pct = v.takeIf { it.endsWith("%") }?.dropLast(1)?.toFloatOrNull()?.div(100f)
            val dp = if (pct == null) (v.toFloatOrNull() ?: lengthEm(v)?.times(16f)) else null
            if (isWidth) {
                if (pct != null) {
                    share = pct
                    width = null
                } else if (dp != null) {
                    width = dp
                    share = null
                }
            } else if (dp != null) {
                height = dp
            }
        }
        return SizeHints(share, width, height)
    }

    private fun floatSide(el: Element, decl: Map<String, String>): Int {
        fun side(v: String?) = when (v?.trim()?.lowercase()) {
            "left", "inline-start" -> -1
            "right", "inline-end" -> 1
            else -> 0
        }
        side(decl["float"]).let { if (it != 0) return it }
        side(el.attr("align")).let { if (it != 0) return it }
        val wrapper = el.parent() ?: return 0
        val wrappers = setOf("a", "span", "div", "figure", "p")
        if (wrapper.normalName() in wrappers && wrapper.children().size == 1 && wrapper.ownText().isBlank()) {
            return side(styles.resolve(wrapper)["float"])
        }
        return 0
    }

    // a small picture in the middle of text stays in its line when the paragraph has text and the book
    // calls it inline, aligns it with the text or asks for it small
    private fun inlineImage(el: Element, decl: Map<String, String>, ctx: Ctx): Boolean {
        val src = el.attr("src").trim()
        if (src.isBlank() || floatSide(el, decl) != 0) return false
        val container = el.parents().firstOrNull { it.normalName() in BLOCKS || it.normalName() == "body" } ?: return false
        if (container.text().isBlank()) return false
        val hints = sizeHints(el, decl)
        val named = el.className().lowercase().let { c -> INLINE_CLASSES.any { it in c } }
        val aligned = decl["vertical-align"] in INLINE_ALIGNS ||
            el.attr("align").lowercase() in setOf("middle", "absmiddle", "bottom", "top")
        val small = (hints.height != null && hints.height <= SMALL_DP) || (hints.width != null && hints.width <= SMALL_DP)
        if (!named && !aligned && !small) return false
        appendRaw(
            PICTURE_CHAR.toString(),
            ctx.copy(fmt = ctx.fmt.copy(image = InlineImage(src, el.attr("alt"), hints.width?.div(16f), hints.height?.div(16f)))),
        )
        return true
    }

    // The word stays in the text, each stretch of it carrying the reading that follows it (<rt>); the readings are not part of
    // the text, so searching and reading aloud see only the word
    private fun ruby(el: Element, ctx: Ctx) {
        // like walk() for text, the element the block's first text came from
        if (open == null && buf.isEmpty()) owner = el.parent()
        val base = StringBuilder()
        fun put(reading: String?) {
            if (base.isBlank()) {
                base.setLength(0)
                return
            }
            val own = reading?.trim()?.takeIf { it.isNotEmpty() }
            if (own == null) {
                append(base.toString(), ctx)
            } else {
                append(base.toString().trim(), ctx.copy(fmt = ctx.fmt.copy(ruby = own)))
            }
            base.setLength(0)
        }
        for (child in el.childNodes()) {
            when {
                child is TextNode -> base.append(child.wholeText)
                child is Element && child.normalName() == "rt" -> put(child.text())
                child is Element && (child.normalName() == "rp" || child.normalName() == "rtc") -> Unit
                child is Element -> base.append(rubyBase(child))
            }
        }
        put(null)
    }

    // the text of a base element, without any readings nested in it
    private fun rubyBase(el: Element): String {
        val out = StringBuilder()
        for (child in el.childNodes()) {
            when {
                child is TextNode -> out.append(child.wholeText)
                child is Element && child.normalName() !in RUBY_READINGS -> out.append(rubyBase(child))
            }
        }
        return out.toString()
    }

    private fun image(el: Element, decl: Map<String, String>) {
        val src = el.attr("src").trim()
        if (src.isBlank()) return
        val hints = sizeHints(el, decl)
        add(
            ImageBlock(
                src,
                el.attr("alt"),
                widthShare = hints.share?.coerceIn(0.05f, 1f),
                widthDp = hints.width,
                heightDp = hints.height,
                side = floatSide(el, decl),
            ),
        )
    }

    private fun svg(el: Element) {
        val raster = el.selectFirst("image")
        if (raster != null) {
            val href = raster.attr("xlink:href").ifEmpty { raster.attr("href") }
            if (href.isNotBlank()) add(ImageBlock(href.trim(), ""))
            return
        }
        val markup = svgMarkup(el)
        add(
            ImageBlock(
                src = "inline-svg-${svgCount++}",
                alt = el.selectFirst("title")?.text().orEmpty().ifBlank { el.attr("aria-label") },
                svg = markup,
                natural = svgSize(el),
            ),
        )
    }

    private fun svgMarkup(el: Element): String {
        var markup = el.outerHtml()
        // jsoup lowercases attribute names that SVG needs in camelCase
        for ((lower, proper) in SVG_ATTRIBUTES) markup = markup.replace(" $lower=", " $proper=")
        if (!markup.contains("xmlns=")) markup = markup.replaceFirst("<svg", "<svg xmlns=\"http://www.w3.org/2000/svg\"")
        return markup
    }

    private fun svgSize(el: Element): IntSize {
        fun px(attr: String) = el.attr(attr).trim().lowercase().takeIf { it.isNotEmpty() && !it.endsWith("%") }
            ?.let { it.removeSuffix("px").toFloatOrNull() ?: lengthEm(it)?.times(16f) }
        val box = el.attr("viewbox").ifEmpty { el.attr("viewBox") }.trim().split(NUMBER_SPLIT).mapNotNull { it.toFloatOrNull() }
        val vw = box.getOrNull(2)
        val vh = box.getOrNull(3)
        var w = px("width")
        var h = px("height")
        if (w == null && h == null && vw != null && vh != null) {
            w = vw
            h = vh
        } else if (w != null && h == null && vw != null && vh != null && vw > 0f) {
            h = w * vh / vw
        } else if (h != null && w == null && vw != null && vh != null && vh > 0f) {
            w = h * vw / vh
        }
        return IntSize((w ?: 300f).toInt().coerceAtLeast(1), (h ?: 150f).toInt().coerceAtLeast(1))
    }

    private fun table(el: Element, parent: Ctx) {
        flush()
        el.children().firstOrNull { it.normalName() == "caption" }?.let { element(it, parent) }
        val ownRows = el.select("tr").filter { it.closest("table") === el }
        val cellElements = ownRows.flatMap { tr -> tr.children().filter { it.normalName() == "td" || it.normalName() == "th" } }
        // a table of one cell only lays things out, so what is inside flows like a div's: text, pictures, other tables
        if (cellElements.size == 1) {
            element(cellElements.single(), parent)
            return
        }
        val rows = ArrayList<List<TableCell>>()
        // a cell spanning rows leaves an empty cell in the rows below so the columns stay lined up:
        // column -> (rows left, colspan)
        val reaching = HashMap<Int, Pair<Int, Int>>()
        for (tr in ownRows) {
            val cells = ArrayList<TableCell>()
            var column = 0

            fun fillReaching() {
                while (true) {
                    val (left, span) = reaching[column] ?: break
                    cells += TableCell(null, span, false)
                    if (left <= 1) reaching.remove(column) else reaching[column] = (left - 1) to span
                    column += span
                }
            }
            for (c in tr.children()) {
                if (c.normalName() != "td" && c.normalName() != "th") continue
                val made = cell(c, parent) ?: continue
                fillReaching()
                val down = made.rows
                if (down > 1) reaching[column] = (down - 1) to made.span
                cells += made
                column += made.span
            }
            fillReaching()
            if (cells.isNotEmpty()) rows += cells
        }
        if (rows.isNotEmpty()) add(TableBlock(rows))
    }

    private fun cell(c: Element, parent: Ctx): TableCell? {
        val decl = styles.resolve(c)
        if (decl["display"] == "none") return null
        val tag = c.normalName()
        val outer = parent.copy(indent = 0, indentBook = 0, leftEm = 0f, rightEm = 0f, firstEm = null, hang = 0f)
        val ctx = ctxOf(c, tag, outer, isBlock = true, decl = decl)
        val align = ctx.align ?: if (tag == "th") Align.Center else null
        val content = SectionParser(styles).fragment(c, ctx.copy(align = align))
        val span = c.attr("colspan").toIntOrNull()?.coerceIn(1, 12) ?: 1
        val down = c.attr("rowspan").toIntOrNull()?.coerceIn(1, 50) ?: 1
        return TableCell(
            join(textOnly(content), '\n'), span, tag == "th", down,
            content.filterIsInstance<ImageBlock>().take(MAX_CELL_PICTURES),
        )
    }

    // a cell holds text only, so a table inside one becomes a line per row
    private fun textOnly(blocks: List<BookBlock>): List<TextBlock> = blocks.flatMap { b ->
        when (b) {
            is TextBlock -> listOf(b)
            is TableBlock -> b.rows.mapNotNull { row -> join(row.mapNotNull { it.block }, ' ') }
            else -> emptyList()
        }
    }

    private fun join(parts: List<TextBlock>, separator: Char): TextBlock? {
        if (parts.isEmpty()) return null
        val text = StringBuilder()
        val spans = ArrayList<Span>()
        for ((i, b) in parts.withIndex()) {
            if (i > 0) text.append(separator)
            val shift = text.length
            text.append(b.text)
            b.spans.mapTo(spans) { Span(it.start + shift, it.end + shift, it.fmt) }
        }
        val first = parts.first()
        return TextBlock(text.toString(), spans, Kind.Para, first.scale, 0, first.align, 0f, 0, BookBox())
    }

    private fun append(raw: String, ctx: Ctx) {
        when (ctx.white) {
            WHITE_PRE -> {
                appendStyled(raw.replace("\r\n", "\n").replace('\r', '\n'), ctx)
                return
            }

            WHITE_LINES -> {
                val text = raw.replace("\r\n", "\n").replace('\r', '\n').replace(LINE_SPACE, "\n")
                    .replace(BLANKS, " ")
                appendStyled(text, ctx)
                return
            }
        }
        val tmp = StringBuilder(raw.length)
        for (ch in raw) {
            if (ch == ' ' || ch == '\n' || ch == '\t' || ch == '\r' || ch == '\u000C') {
                val last = if (tmp.isNotEmpty()) tmp.last() else if (buf.isNotEmpty()) buf.last() else '\n'
                if (last != ' ' && last != '\n') tmp.append(' ')
            } else {
                tmp.append(ch)
            }
        }
        if (tmp.isNotEmpty()) appendStyled(tmp.toString(), ctx)
    }

    // text-transform and small caps swap letters one for one, so positions don't move
    private fun appendStyled(text: String, ctx: Ctx) {
        if (ctx.transform == Transform.None && !ctx.smallCaps) {
            appendRaw(text, ctx)
            return
        }
        val chars = StringBuilder(text.length)
        var wordStart = buf.isEmpty() || !buf.last().isLetterOrDigit()
        for (ch in text) {
            chars.append(
                when (ctx.transform) {
                    Transform.Upper -> Character.toUpperCase(ch)
                    Transform.Lower -> Character.toLowerCase(ch)
                    Transform.Capitalize -> if (wordStart && ch.isLetter()) Character.toUpperCase(ch) else ch
                    Transform.None -> ch
                },
            )
            wordStart = !ch.isLetterOrDigit() && ch != '\''
        }
        val shaped = chars.toString()
        if (!ctx.smallCaps) {
            appendRaw(shaped, ctx)
            return
        }
        var i = 0
        while (i < text.length) {
            val lower = text[i].isLowerCase()
            var j = i
            while (j < text.length && text[j].isLowerCase() == lower) j++
            if (lower) {
                val smaller = ctx.copy(fmt = ctx.fmt.copy(sizeRel = ctx.fmt.sizeRel * 0.8f))
                appendRaw(shaped.substring(i, j).map { Character.toUpperCase(it) }.joinToString(""), smaller)
            } else {
                appendRaw(shaped.substring(i, j), ctx)
            }
            i = j
        }
    }

    private fun appendRaw(text: String, ctx: Ctx) {
        if (text.isEmpty()) return
        val initial = firstLetter
        if (initial != null && text.isNotBlank()) {
            firstLetter = null
            val drop = firstLetterDrop
            firstLetterDrop = false
            val cut = initialLength(text)
            if (cut > 0) {
                appendRaw(text.substring(0, cut), initial)
                // only when the letter opened the block: a drop cap in the middle of something would have nothing to sink into
                if (drop && buf.length == cut) openDrop = cut
                appendRaw(text.substring(cut), ctx)
                return
            }
        }
        if (buf.isEmpty()) {
            if (text.isBlank() && ctx.white == WHITE_COLLAPSE) return
            open = ctx
            val top = before ?: pendingBefore
            openBox = BookBox(
                indent = ctx.indentBook,
                leftEm = ctx.leftEm,
                rightEm = ctx.rightEm,
                firstEm = ctx.firstEm,
                beforeEm = if (before != null || pendingBefore != null) maxOf(before ?: 0f, pendingBefore ?: 0f) else null,
                afterEm = after,
            )
            if (top != null) pendingBefore = null
            marker?.let {
                buf.append(it)
                spans += Span(0, it.length, ctx.fmt.copy(link = null, color = null))
                marker = null
            }
        }
        val start = buf.length
        buf.append(text)
        val last = spans.lastOrNull()
        // two ruby words next to each other keep their own readings
        if (last != null && last.end == start && last.fmt == ctx.fmt && ctx.fmt.ruby == null) {
            spans[spans.lastIndex] = Span(last.start, buf.length, last.fmt)
        } else {
            spans += Span(start, buf.length, ctx.fmt)
        }
    }

    private fun flush() {
        val ctx = open
        var end = buf.length
        while (end > 0 && (buf[end - 1] == ' ' || buf[end - 1] == '\n' || buf[end - 1] == ' ' && ctx?.white != WHITE_PRE)) end--
        if (ctx != null && end > 0) {
            val text = buf.substring(0, end)
            val kept = spans.mapNotNull { s ->
                if (s.start >= end) null else if (s.end > end) Span(s.start, end, s.fmt) else s
            }
            add(
                TextBlock(
                    text, kept, ctx.kind, ctx.scale, ctx.indent, ctx.align, ctx.hang, 0, openBox,
                    path = owner?.let(paths::blockOf),
                    dropLength = if (openDrop < end) openDrop else 0,
                ),
            )
        }
        buf.setLength(0)
        spans.clear()
        open = null
        owner = null
        firstLetter = null
        firstLetterDrop = false
        openDrop = 0
    }

    private companion object {
        val NOTE_MARK = Regex("[\\[(]?[0-9]{1,3}[\\])]?|[*\u2020\u2021\u00a7#]{1,3}")
        // a big first letter stays on its line (it isn't a real drop cap)
        const val MAX_INITIAL = 2.4f

        // a drop cap is at least this big, so it has something to sink, and at most this
        const val MIN_DROP_CAP = 2.4f
        const val MAX_DROP_CAP = 4f

        val RUBY_READINGS = setOf("rt", "rp", "rtc")

        const val SMALL_DP = 56f
        val INLINE_CLASSES = listOf("inline", "emoji", "icon", "glyph", "gaiji", "symbol", "smiley", "char")
        val INLINE_ALIGNS = setOf("middle", "text-bottom", "text-top", "bottom", "top", "baseline")

        const val OPENING_MARKS = "\"'“‘«„‚([¿¡"

        // elements that only hold blocks: their margins go to the first and last block inside
        val CONTAINERS = setOf(
            "div", "section", "article", "aside", "header", "footer", "nav", "main", "figure", "details", "form", "fieldset",
        )

        val ROMAN = listOf(
            1000 to "M", 900 to "CM", 500 to "D", 400 to "CD", 100 to "C", 90 to "XC", 50 to "L", 40 to "XL", 10 to "X", 9 to "IX",
            5 to "V", 4 to "IV", 1 to "I",
        )

        val SVG_ATTRIBUTES = listOf(
            "viewbox" to "viewBox", "preserveaspectratio" to "preserveAspectRatio", "gradientunits" to "gradientUnits",
            "gradienttransform" to "gradientTransform", "patternunits" to "patternUnits", "patterntransform" to "patternTransform",
            "clippathunits" to "clipPathUnits", "maskunits" to "maskUnits", "stddeviation" to "stdDeviation",
            "textlength" to "textLength", "lengthadjust" to "lengthAdjust", "startoffset" to "startOffset",
            "spreadmethod" to "spreadMethod", "markerwidth" to "markerWidth", "markerheight" to "markerHeight",
            "refx" to "refX", "refy" to "refY",
        )
    }
}

private val NUMBER_SPLIT = Regex("[\\s,]+")
private val LINE_SPACE = Regex("[ \\t\\u000C]*\\n[ \\t\\u000C]*")

private val BLANKS = Regex("[ \\t\\u000C]+")
