package com.romanianguy.klover.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.romanianguy.klover.data.prefs.VerticalEnglish
import com.romanianguy.klover.data.prefs.VerticalText
import com.romanianguy.klover.ui.reader.book.BookLayout
import com.romanianguy.klover.ui.reader.book.BookStyle
import com.romanianguy.klover.ui.reader.book.layoutBook
import com.romanianguy.klover.ui.reader.book.parseBookSection
import com.romanianguy.klover.ui.reader.book.ImagePiece
import com.romanianguy.klover.ui.reader.book.TextPiece
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

// the layout on the real text engine: random books at random screen sizes must lay out, in reasonable time, with
// positions that are numbers
@RunWith(AndroidJUnit4::class)
class BookLayoutDeviceTest {
    private val declarations = listOf(
        "font-size:300%", "font-size:60%", "text-indent:3em", "text-indent:-2em", "margin-left:4em", "margin-right:30em",
        "margin-top:40em", "margin-bottom:12em", "letter-spacing:0.3em", "text-align:justify", "text-align:center",
        "text-align:right", "font-weight:bold", "font-style:italic", "page-break-before:always", "float:left", "float:right",
        "width:40%", "white-space:pre", "text-transform:uppercase", "font-variant:small-caps", "color:#fff", "color:#000",
    )
    private val words = listOf(
        "the", "field", "was", "quiet", "and", "light", "came", "in", "low", "across", "furrows", "supercalifragilistic" +
            "expialidocious".repeat(4), "שלום", "עולם", "مرحبا", "日本語のテキストです。", "<ruby>漢字<rt>かんじ</rt></ruby>", "<ruby>人<rt>ひとびとひとびと</rt></ruby><ruby>人<rt>ひと</rt></ruby>", "𠮷野", "が", "é", "3.14","12月5日", "2026", "<img src=\"b.png\" height=\"20\"/>", "😀", "a­b", "x".repeat(120),
    )

    private fun text(r: Random): String = (0 until r.nextInt(1, 90)).joinToString(" ") { words.random(r) }

    private var budget = 0

    private fun node(r: Random, depth: Int, out: StringBuilder) {
        if (depth > 8 || budget-- <= 0 || r.nextInt(5) == 0) {
            out.append(text(r))
            return
        }
        val style = if (r.nextInt(3) == 0) " style=\"${declarations.random(r)};${declarations.random(r)}\"" else ""
        when (r.nextInt(12)) {
            0 -> out.append("<h${r.nextInt(1, 4)}$style>").append(text(r)).append("</h1>")
            1 -> out.append("<img src=\"a.png\" width=\"${listOf(10, 100, 400, 5000).random(r)}\"$style/>")
            2 -> out.append("<p>").append(text(r)).append("<img src=\"b.png\" width=\"20\"/>").append(text(r)).append("</p>")
            3 -> {
                out.append("<table>")
                repeat(r.nextInt(1, 5)) {
                    out.append("<tr>")
                    repeat(r.nextInt(1, 7)) {
                        out.append("<td colspan=\"${r.nextInt(1, 3)}\" rowspan=\"${r.nextInt(1, 4)}\"").append(if (r.nextInt(4) == 0) " style=\"font-size:300%\"" else "").append('>')
                        out.append(text(r))
                        if (r.nextInt(3) == 0) out.append("<img src=\"b.png\" width=\"20\"/>")
                        if (r.nextInt(3) == 0) out.append("<img src=\"a.png\"/>")
                        out.append("</td>")
                    }
                    out.append("</tr>")
                }
                out.append("</table>")
            }

            4 -> out.append("<ul>").also { repeat(r.nextInt(1, 6)) { out.append("<li>").append(text(r)).append("</li>") } }.append("</ul>")
            5 -> out.append("<pre>").append(text(r).replace(' ', '\n')).append("</pre>")
            6 -> out.append("<blockquote$style>").also { repeat(r.nextInt(1, 3)) { node(r, depth + 1, out) } }.append("</blockquote>")
            7 -> out.append("<hr/>")
            else -> out.append("<p$style>").also { repeat(r.nextInt(1, 4)) { node(r, depth + 1, out) } }.append("</p>")
        }
    }

    private fun section(seed: Int): String {
        val r = Random(seed)
        budget = 40
        return StringBuilder().also { repeat(r.nextInt(1, 6)) { _ -> node(r, 0, it) } }.toString()
    }

    @Test
    fun randomBooksLayOutAtRandomSizes() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = createFontFamilyResolver(context)
        val sizes = mapOf("a.png" to IntSize(800, 1200), "b.png" to IntSize(40, 40))
        for (seed in 0 until 500) {
            val r = Random(seed * 31)
            val model = parseBookSection(section(seed))
            repeat(2) { variant ->
                val density = Density(listOf(1f, 2f, 2.75f, 3.5f).random(r))
                val width = r.nextInt(240, 1300)
                val height = r.nextInt(400, 2500)
                val style = BookStyle(
                    columns = if (r.nextBoolean()) 1 else 2,
                    sidePadDp = r.nextInt(0, 40),
                    topPadDp = r.nextInt(0, 60),
                    bottomPadDp = r.nextInt(0, 60),
                    fontSizeDp = r.nextInt(10, 42),
                    background = Color.Black,
                    text = Color.White,
                    link = Color.Cyan,
                    selection = Color.Gray,
                    word = Color.Gray,
                    lineHeight = r.nextInt(10, 26) / 10f,
                    justify = r.nextBoolean(),
                    indent = r.nextBoolean(),
                    hyphenate = r.nextBoolean(),
                    bookStyles = r.nextBoolean(),
                    paragraphGap = if (r.nextBoolean()) null else r.nextInt(0, 20) / 10f,
                )
                val direction = if (r.nextInt(4) == 0) LayoutDirection.Rtl else LayoutDirection.Ltr
                val started = System.nanoTime()
                val laid = try {
                    layoutBook(model, style, width, height, density, direction, resolver, sizes, emptyMap()) { }
                } catch (e: Throwable) {
                    throw AssertionError("seed $seed/$variant ${width}x$height d${density.density} threw ${e::class.simpleName}: ${e.message}\n${section(seed)}", e)
                }
                val ms = (System.nanoTime() - started) / 1_000_000
                assertTrue("seed $seed/$variant took $ms ms for ${width}x$height", ms < 6_000)
                assertTrue("no screens for seed $seed", laid.count >= 1)
                for (screen in laid.screens) for (p in screen) {
                    assertTrue("bad position in seed $seed/$variant: ${p.x} ${p.y} ${p.w} ${p.h}", p.x.isFinite() && p.y.isFinite() && p.w.isFinite() && p.h.isFinite())
                }
            }
        }
    }

    private fun laidBook(html: String, width: Int, height: Int, images: Map<String, IntSize> = emptyMap()): BookLayout {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val style = BookStyle(
            columns = 1, sidePadDp = 10, topPadDp = 10, bottomPadDp = 10, fontSizeDp = 18,
            background = Color.Black, text = Color.White, link = Color.Cyan, selection = Color.Gray, word = Color.Gray,
        )
        return layoutBook(
            parseBookSection(html), style, width, height, Density(2f), LayoutDirection.Ltr,
            createFontFamilyResolver(context), images, emptyMap(),
        ) { }
    }

    private fun laidOut(html: String, width: Int, height: Int, images: Map<String, IntSize> = emptyMap()): List<List<com.romanianguy.klover.ui.reader.book.Piece>> =
        laidBook(html, width, height, images).screens

    @Test
    fun aRowTallerThanAScreenCarriesOnInTheNextScreen() {
        val long = (1..400).joinToString(" ") { "word$it" }
        val screens = laidOut("<table><tr><td>$long</td><td>short</td></tr></table>", 700, 900)
        assertTrue("the row was not split: ${screens.size} screens", screens.size >= 2)
        val text = screens.flatten().filterIsInstance<TextPiece>().filter { it.block.text.startsWith("word1 ") }
        assertTrue("the long cell is in more than one part", text.size >= 2)
        // every line of the cell is drawn once
        assertEquals(text.first().layout.lineCount, text.sumOf { p ->
            (p.layout.getLineForOffset(p.charTo - 1) - p.layout.getLineForOffset(p.charFrom) + 1)
        })
    }

    @Test
    fun aCellReachingDownKeepsItsRowsOnOneScreen() {
        val rows = (1..30).joinToString("") { "<tr><td>row $it</td></tr>" }
        val html = "<table><tr><td rowspan='3'>tall cell</td><td>top</td></tr><tr><td>middle</td></tr><tr><td>bottom</td></tr>$rows</table>"
        val screens = laidOut(html, 700, 520)
        val tall = screens.indexOfFirst { s -> s.any { it is TextPiece && it.block.text == "tall cell" } }
        assertTrue(tall >= 0)
        for (word in listOf("top", "middle", "bottom")) {
            assertTrue("$word is on the screen of the tall cell", screens[tall].any { it is TextPiece && it.block.text == word })
        }
    }

    @Test
    fun aPictureInACellIsDrawnInsideIt() {
        val html = "<table><tr><td><img src='a.png'/>caption</td><td>side</td></tr></table>"
        val screens = laidOut(html, 700, 1200, mapOf("a.png" to IntSize(400, 300)))
        val pictures = screens.flatten().filterIsInstance<ImagePiece>()
        assertEquals(1, pictures.size)
        val caption = screens.flatten().filterIsInstance<TextPiece>().first { it.block.text == "caption" }
        assertTrue("the caption sits above or below the picture, not over it", caption.y >= pictures[0].y + pictures[0].h - 1f || caption.y + caption.h <= pictures[0].y + 1f)
        val side = screens.flatten().filterIsInstance<TextPiece>().first { it.block.text == "side" }
        assertTrue("the picture stays in its own cell: ${pictures[0].x}+${pictures[0].w} against ${side.x}", pictures[0].x + pictures[0].w <= side.x + 1f)
        assertTrue("and on the page", pictures[0].x >= 0f && pictures[0].x + pictures[0].w <= 700f)
    }

    @Test
    fun aPictureInAWideCellSitsBesideItsText() {
        val html = "<table><tr><td><img src='a.png'/>" + "caption words ".repeat(8) + "</td></tr><tr><td>row two</td></tr></table>"
        // a single cell is not a table, so make it a two cell row with a wide first cell
        val wide = html.replace("</td></tr><tr><td>row two", "</td><td>x</td></tr><tr><td>row two")
        val screens = laidOut(wide, 1400, 1600, mapOf("a.png" to IntSize(400, 300)))
        val picture = screens.flatten().filterIsInstance<ImagePiece>().first()
        val caption = screens.flatten().filterIsInstance<TextPiece>().first { it.block.text.startsWith("caption") }
        assertTrue("the text starts to the right of the picture", caption.x >= picture.x + picture.w - 1f)
        assertTrue("on the same level", caption.y < picture.y + picture.h)
    }

    @Test
    fun aGroupOfRowsTallerThanAScreenBreaksBetweenRows() {
        val rows = (1..40).joinToString("") { "<tr><td>row number $it</td></tr>" }
        val html = "<table><tr><th rowspan='41'>side</th><td>row number 0</td></tr>$rows</table>"
        val screens = laidOut(html, 700, 520)
        assertTrue("more than one screen: ${screens.size}", screens.size >= 2)
        val last = screens.last().filterIsInstance<TextPiece>().map { it.block.text }
        assertTrue("the last row is shown on the last screen: $last", last.contains("row number 40"))
    }

    @Test
    fun aDropCapSinksIntoTheFirstLinesOfItsParagraph() {
        val words = "word ".repeat(120)
        val html = "<style>p.d::first-letter{float:left;font-size:4em}</style><p class='d'>Once upon a time " + words + "</p>"
        val screens = laidOut(html, 900, 1400)
        val pieces = screens.flatten().filterIsInstance<TextPiece>()
        val letter = pieces.first { it.block.text == "O" }
        val beside = pieces.filter { it.block.text.startsWith("nce upon") }
        assertTrue("the paragraph follows the letter", beside.isNotEmpty())
        val first = beside.first()
        assertTrue("the first lines start to the right of the letter", first.x >= letter.x + letter.w - 1f)
        assertTrue("and begin at its top", first.y <= letter.y + 2f)
        // the lines under the letter go back to the full width
        val rest = pieces.filter { it !== letter && it !== first && it.block.text.length > 20 }
        assertTrue("the rest of the paragraph is full width", rest.any { it.x < first.x - 1f })
        assertTrue("the letter does not stand below the short lines", letter.y + letter.layout.getLineBaseline(0) <= first.y + first.h + 2f)
    }

    @Test
    fun aDropCapInACentredParagraphStaysAtTheLeft() {
        val html = "<style>p.d::first-letter{float:left;font-size:4em}</style><p class='d' style='text-align:center'>Once upon a time " +
            "word ".repeat(120) + "</p>"
        val pieces = laidOut(html, 900, 1400).flatten().filterIsInstance<TextPiece>()
        val letter = pieces.first { it.block.text == "O" }
        val first = pieces.first { it.block.text.startsWith("nce upon") }
        assertTrue("the letter is as wide as itself: ${letter.w}", letter.w < 300f)
        assertTrue("and stands at the left: ${letter.x}", letter.x < 100f)
        assertTrue("the lines beside it follow", first.x >= letter.x + letter.w - 1f)
    }

    @Test
    fun aDropCapWithNothingToSinkIntoStaysOnItsLineAtTheNormalSize() {
        val html = "<style>p.d::first-letter{float:left;font-size:4em}</style><p class='d'>Hi</p>"
        val pieces = laidOut(html, 900, 1400).flatten().filterIsInstance<TextPiece>()
        val line = pieces.single()
        assertEquals("Hi", line.block.text)
        assertTrue("no bigger than a plain big letter", line.block.spans.all { it.fmt.sizeRel <= 2.4f })
    }

    @Test
    fun aRowWithAPictureAndMoreThanAScreenOfTextIsCutBetweenLines() {
        val long = (1..500).joinToString(" ") { "word$it" }
        val screens = laidOut("<table><tr><td><img src='a.png'/>$long</td><td>short</td></tr></table>", 700, 900, mapOf("a.png" to IntSize(400, 300)))
        assertTrue("the row was not split: ${screens.size} screens", screens.size >= 2)
        val text = screens.flatten().filterIsInstance<TextPiece>().filter { it.block.text.startsWith("word1 ") }
        assertTrue("the long cell is in more than one part", text.size >= 2)
        assertEquals(text.first().layout.lineCount, text.sumOf { p ->
            (p.layout.getLineForOffset(p.charTo - 1) - p.layout.getLineForOffset(p.charFrom) + 1)
        })
        assertEquals("the picture is drawn once", 1, screens.flatten().filterIsInstance<ImagePiece>().size)
    }

    @Test
    fun picturesInACellTallerThanAScreenGoOnToTheNextScreen() {
        val html = "<table><tr><td>" + "<img src='a.png' style='width:100%'/>".repeat(5) + "</td><td>side</td></tr></table>"
        val screens = laidOut(html, 700, 400, mapOf("a.png" to IntSize(400, 300)))
        val where = screens.map { s -> s.filterIsInstance<ImagePiece>().map { "${it.y}+${it.h}" } }
        assertTrue("more than one screen: $where", screens.size >= 2)
        val pictures = screens.flatten().filterIsInstance<ImagePiece>()
        assertEquals("pictures: $where", 5, pictures.size)
        for (screen in screens) for (p in screen.filterIsInstance<ImagePiece>()) {
            assertTrue("a picture reaches below its screen: ${p.y + p.h}", p.y + p.h <= 400f)
        }
    }

    @Test
    fun theSpeechOfASplitRowIsFoundOnTheScreenThatShowsIt() {
        val a = (1..300).joinToString(" ") { "alpha$it" }
        val b = (1..300).joinToString(" ") { "beta$it" }
        val html = "<table><tr><td>$a</td><td>$b</td></tr></table>"
        val book = laidBook(html, 700, 900)
        val speech = parseBookSection(html).speech
        assertTrue("the row was not split: ${book.count} screens", book.count >= 2)
        for (word in listOf("alpha2 ", "alpha150 ", "alpha299 ", "beta2 ", "beta150 ", "beta299 ")) {
            val at = speech.indexOf(word)
            val shown = book.screens.indexOfFirst { s -> s.any { it is TextPiece && at >= it.speechFrom && at < it.speechTo } }
            assertEquals("the screen of $word", shown, book.screenOfSpeech(at))
        }
    }

    @Test
    fun randomBooksLayOutVerticallyToo() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = createFontFamilyResolver(context)
        val sizes = mapOf("a.png" to IntSize(800, 1200), "b.png" to IntSize(40, 40))
        for (seed in 0 until 150) {
            val r = Random(seed * 17)
            val model = parseBookSection(section(seed))
            for (english in VerticalEnglish.entries) {
                val style = BookStyle(
                    columns = if (r.nextBoolean()) 1 else 2,
                    sidePadDp = 12, topPadDp = 12, bottomPadDp = 12, fontSizeDp = r.nextInt(12, 34),
                    background = Color.Black, text = Color.White, link = Color.Cyan, selection = Color.Gray, word = Color.Gray,
                    bookStyles = r.nextBoolean(),
                    vertical = VerticalText.All,
                    verticalEnglish = english,
                    wordSpacing = if (r.nextBoolean()) 0.3f else 0f,
                )
                val laid = try {
                    layoutBook(model, style, r.nextInt(300, 1200), r.nextInt(500, 2200), Density(2f), LayoutDirection.Ltr, resolver, sizes, emptyMap()) { }
                } catch (e: Throwable) {
                    throw AssertionError("vertical seed $seed/$english threw ${e::class.simpleName}: ${e.message} ${section(seed)}", e)
                }
                assertTrue(laid.count >= 1)
                for (screen in laid.screens) for (p in screen) {
                    assertTrue("bad vertical position in seed $seed/$english: ${p.x} ${p.y} ${p.w} ${p.h}", p.x.isFinite() && p.y.isFinite() && p.w.isFinite() && p.h.isFinite())
                }
            }
        }
    }
}
