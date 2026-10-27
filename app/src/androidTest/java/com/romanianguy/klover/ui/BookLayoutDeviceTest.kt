package com.romanianguy.klover.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.romanianguy.klover.ui.reader.book.BookStyle
import com.romanianguy.klover.ui.reader.book.layoutBook
import com.romanianguy.klover.ui.reader.book.parseBookSection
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
            "expialidocious".repeat(4), "שלום", "עולם", "مرحبا", "日本語のテキストです。", "😀", "a­b", "x".repeat(120),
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
                        out.append("<td colspan=\"${r.nextInt(1, 3)}\"").append(if (r.nextInt(4) == 0) " style=\"font-size:300%\"" else "").append('>')
                        out.append(text(r))
                        if (r.nextInt(3) == 0) out.append("<img src=\"b.png\" width=\"20\"/>")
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
}
