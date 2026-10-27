package com.romanianguy.klover.ui.reader.book

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

// random and badly formed sections: the parser must never throw, and what it returns must be consistent, because the
// layout and the read-aloud highlight index into it without checking
class BookParserFuzzTest {
    private val tags = listOf(
        "p", "div", "span", "a", "b", "i", "em", "strong", "small", "sup", "sub", "u", "s", "code", "pre", "blockquote",
        "h1", "h2", "h3", "h6", "ul", "ol", "li", "dl", "dt", "dd", "table", "tr", "td", "th", "thead", "caption", "figure",
        "figcaption", "section", "center", "ruby", "rt", "br", "hr", "img", "svg", "details", "summary", "font", "q",
    )

    private val declarations = listOf(
        "font-weight:bold", "font-style:italic", "text-align:center", "text-align:justify", "text-indent:2em",
        "margin-left:3em", "margin-left:-5em", "margin:0 auto", "margin-top:99999em", "padding-left:1e9em", "color:#f00",
        "color:rgb(1,2,3)", "color:", "color:#", "color:rgba(0,0,0,.5)", "font-size:300%", "font-size:0", "font-size:-1em",
        "font-size:1e400px", "letter-spacing:5em", "letter-spacing:-9em", "text-transform:uppercase",
        "font-variant:small-caps", "display:none", "display:block", "display:inline", "display:list-item",
        "white-space:pre", "white-space:pre-line", "page-break-before:always", "break-after:page", "float:left",
        "float:right", "width:50%", "width:-3px", "height:0", "width:NaN", "list-style-type:upper-roman",
        "list-style-type:lower-alpha", "line-height:0", "vertical-align:super", "text-decoration:line-through",
        "font-family:'x',serif", "font-family:", ";;;", "}", "{", "content:'x'", "margin-right:50%",
    )

    private val selectors = listOf(
        "p", ".a", "#b", "div > p", "p + p", "p:first-child", "p::before", "p::after", "p::first-letter", "*", "body",
        "a[href]", "div p span", ".reading-section p", "li:nth-child(2n+1)", "h1,h2", ":not(p)", "p:empty", "[",
        "p.", "::", "@", "p>>p", "td:nth-of-type(odd)",
    )

    private val texts = listOf(
        "Hello", " ", "  spaced   out  ", "\n\n", "\t", "a b", "​", "é", "😀", "\uD83D", "\uDE00",
        "שלום עולם", "مرحبا", "日本語のテキスト", "한국어", "A".repeat(500), "word ".repeat(50), "&amp;", "&lt;", "&#xD800;",
        "&#0;", "&#x110000;", "<", ">", "\"", "'", " ", "\u0000", "￼",
    )

    private val contents = listOf(
        "'x'", "'\\201C'", "'\\'", "'\\1F600 '", "attr(href)", "attr(nope)", "counter(c)", "counters(c,'.')", "url(x.png)",
        "open-quote", "close-quote", "no-open-quote", "'a' 'b'", "''", "\"", "'unterminated",
    )

    private fun style(r: Random): String = buildString {
        repeat(r.nextInt(0, 6)) {
            append(selectors.random(r)).append('{')
            repeat(r.nextInt(0, 4)) { append(declarations.random(r)).append(';') }
            if (r.nextInt(10) != 0) append('}')
            append('\n')
        }
        if (r.nextInt(5) == 0) append("@media screen{p{font-weight:bold}}@media print{p{display:none}}")
        if (r.nextInt(5) == 0) append("@font-face{font-family:'f';src:url(a.ttf) format('truetype'),url(b.woff)}")
        if (r.nextInt(5) == 0) append("@font-face{src:}@font-face{")
        if (r.nextInt(4) == 0) append("p::before{content:${contents.random(r)}}p::after{content:${contents.random(r)}}")
    }

    private fun attrs(tag: String, r: Random): String = buildString {
        if (r.nextInt(3) == 0) append(" class=\"a b\"")
        if (r.nextInt(5) == 0) append(" id=\"b\"")
        if (r.nextInt(3) == 0) append(" style=\"").append((0 until r.nextInt(1, 4)).joinToString(";") { declarations.random(r) }).append('"')
        if (r.nextInt(20) == 0) append(" hidden")
        when (tag) {
            "td", "th" -> {
                if (r.nextInt(3) == 0) append(" colspan=\"${listOf("0", "1", "2", "99999999", "-4", "x", "", "2147483648").random(r)}\"")
                if (r.nextInt(3) == 0) append(" rowspan=\"${listOf("0", "1", "2", "99999999", "-4", "x", "").random(r)}\"")
            }

            "ol" -> if (r.nextInt(2) == 0) append(" start=\"${listOf("0", "-3", "99999999999", "x", "", "3").random(r)}\"")
            "li" -> if (r.nextInt(3) == 0) append(" value=\"${listOf("0", "-3", "x", "5").random(r)}\"")
            "a" -> if (r.nextInt(2) == 0) append(" href=\"${listOf("#x", "chapter2.xhtml#a", "http://e.com", "", "javascript:x", "../..//..").random(r)}\"")
            "img" -> {
                append(" src=\"${listOf("a.png", "", "data:image/png;base64,AAAA", "../../x.jpg", "http://e/x.png").random(r)}\"")
                if (r.nextInt(2) == 0) append(" width=\"${listOf("0", "-5", "99999", "50%", "x", "", "1e9").random(r)}\"")
                if (r.nextInt(2) == 0) append(" height=\"${listOf("0", "-5", "99999", "x", "").random(r)}\"")
                if (r.nextInt(3) == 0) append(" alt=\"${texts.random(r)}\"")
                if (r.nextInt(4) == 0) append(" align=\"${listOf("left", "right", "middle", "x").random(r)}\"")
            }
        }
    }

    private var budget = 0

    private fun node(r: Random, depth: Int, out: StringBuilder) {
        if (depth > 40 || budget-- <= 0 || r.nextInt(6) == 0) {
            out.append(texts.random(r))
            return
        }
        val tag = tags.random(r)
        val closed = r.nextInt(12) != 0
        out.append('<').append(tag).append(attrs(tag, r))
        if (tag == "svg" && r.nextBoolean()) out.append(" viewBox=\"${listOf("0 0 10 10", "0 0 0 0", "x", "0 0 -1 -1", "").random(r)}\"")
        out.append('>')
        if (tag == "svg") out.append("<circle r=\"5\"/><text>${texts.random(r)}</text>")
        if (tag !in setOf("br", "hr", "img")) {
            repeat(r.nextInt(0, 5)) { node(r, depth + 1, out) }
            if (closed) out.append("</").append(tag).append('>')
        }
        if (r.nextInt(8) == 0) out.append(texts.random(r))
    }

    private fun section(seed: Int): String {
        val r = Random(seed)
        val out = StringBuilder()
        budget = 80
        if (r.nextInt(3) != 0) out.append("<style>").append(style(r)).append("</style>")
        repeat(r.nextInt(1, 8)) { node(r, 0, out) }
        if (r.nextInt(10) == 0) out.append("<p>".repeat(r.nextInt(1, 200)))
        return out.toString()
    }

    private fun check(model: BookModel, html: String) {
        val speech = model.speech
        fun verify(b: TextBlock) {
            assertTrue("span out of range in: $html", b.spans.all { it.start in 0..it.end && it.end <= b.text.length })
            assertTrue("speech start out of range in: $html", b.speechStart in 0..speech.length)
            val slice = speech.substring(b.speechStart, minOf(speech.length, b.speechStart + b.text.length))
            assertEquals("speech must match the block text in: $html", b.text.replace(PICTURE_CHAR, ' '), slice)
        }
        for (b in model.blocks) when (b) {
            is TextBlock -> verify(b)
            is TableBlock -> b.rows.forEach { row ->
                row.forEach { c ->
                    assertTrue("cell span below one in: $html", c.span >= 1)
                    c.block?.let(::verify)
                }
            }

            else -> Unit
        }
    }

    @Test
    fun randomSectionsNeverThrowAndStayConsistent() {
        for (seed in 0 until 4000) {
            val html = section(seed)
            val model = try {
                parseBookSection(html)
            } catch (e: Throwable) {
                throw AssertionError("seed $seed threw ${e::class.simpleName}: ${e.message}\n$html", e)
            }
            check(model, html)
        }
    }

    @Test
    fun deepNestingDoesNotOverflowTheStack() {
        val depth = 3000
        val html = "<div>".repeat(depth) + "text" + "</div>".repeat(depth)
        assertTrue("divs", parseBookSection(html).speech.contains("text"))
        val spans = "<span><b>".repeat(depth) + "deep" + "</b></span>".repeat(depth)
        assertTrue("spans", parseBookSection(spans).speech.contains("deep"))
        val lists = "<ul><li>".repeat(depth) + "leaf"
        assertTrue("lists", parseBookSection(lists).speech.contains("leaf"))
        // past the parser library's own depth limit nothing is promised except that it ends
        parseBookSection("<table><tr><td>".repeat(depth) + "cell")
    }

    @Test
    fun aHugeSectionParsesInReasonableTime() {
        val html = "<p>" + "word ".repeat(400_000) + "</p>"
        val start = System.nanoTime()
        parseBookSection(html)
        val ms = (System.nanoTime() - start) / 1_000_000
        assertTrue("took $ms ms", ms < 8_000)
    }
}
