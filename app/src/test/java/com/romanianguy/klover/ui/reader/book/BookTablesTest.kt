package com.romanianguy.klover.ui.reader.book

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookTablesTest {
    @Test
    fun aTableInsideACellKeepsItsText() {
        val m = parseBookSection(
            "<table><tr><td>outer<table><tr><td>inner</td><td>two</td></tr></table>after</td><td>side</td></tr></table>",
        )
        assertTrue(m.speech, m.speech.contains("outer\ninner two\nafter"))
        assertTrue(m.speech.contains("side"))
    }

    @Test
    fun aTableOfOneCellFlowsLikeADiv() {
        val m = parseBookSection("<table><tr><td><p>one</p><img src='a.png'/><p>two</p></td></tr></table>")
        assertEquals(listOf("TextBlock", "ImageBlock", "TextBlock"), m.blocks.map { it::class.simpleName })
        assertEquals("one\ntwo", m.speech)
    }

    @Test
    fun aWrapperTableAroundATableStillShowsTheInnerOne() {
        val m = parseBookSection(
            "<table><tr><td><table><tr><td>a</td><td>b</td></tr><tr><td>c</td><td>d</td></tr></table></td></tr></table>",
        )
        val table = m.blocks.single() as TableBlock
        assertEquals(2, table.rows.size)
        assertEquals(2, table.rows[0].size)
    }

    @Test
    fun aTableOfSeveralCellsStaysATable() {
        val m = parseBookSection("<table><tr><td>a</td><td>b</td></tr></table>")
        assertTrue(m.blocks.single() is TableBlock)
    }

    @Test
    fun deeplyNestedTablesKeepTheirText() {
        val html = "<table><tr><td>".repeat(100) + "cell"
        assertTrue(parseBookSection(html).speech.contains("cell"))
    }

    @Test
    fun aCellKnowsHowManyRowsItReaches() {
        val m = parseBookSection("<table><tr><td rowspan='3'>a</td><td>b</td></tr><tr><td>c</td></tr><tr><td>d</td></tr></table>")
        val table = m.blocks.single() as TableBlock
        assertEquals(3, table.rows[0][0].rows)
        assertEquals(1, table.rows[0][1].rows)
        assertEquals(1, table.rows[1][0].rows)
    }

    @Test
    fun picturesInACellOfSeveralCellsAreKept() {
        val m = parseBookSection(
            "<table><tr><td><img src='a.png'/><p>first</p></td><td><img src='b.png'/><img src='c.png'/></td></tr></table>",
        )
        val row = (m.blocks.single() as TableBlock).rows.single()
        assertEquals("first", row[0].block!!.text)
        assertEquals(listOf("a.png"), row[0].images.map { it.src })
        assertEquals(null, row[1].block)
        assertEquals(listOf("b.png", "c.png"), row[1].images.map { it.src })
        assertEquals(listOf("a.png", "b.png", "c.png"), m.images)
    }

    @Test
    fun aCellWithManyPicturesKeepsTheFirstFew() {
        val html = "<table><tr><td>x</td><td>" + "<img src='p.png'/>".repeat(40) + "</td></tr></table>"
        val row = (parseBookSection(html).blocks.single() as TableBlock).rows.single()
        assertEquals(6, row[1].images.size)
    }

    @Test
    fun aCentredParagraphKeepsItsDropCap() {
        val m = parseBookSection(
            "<style>p.d::first-letter{float:left;font-size:4em}</style><p class='d' style='text-align:center'>Once upon a time.</p>",
        )
        val block = m.blocks.single() as TextBlock
        assertEquals(1, block.dropLength)
        assertEquals(Align.Center, block.align)
        // a font size in the book's styles is held to 3em
        assertEquals(3f, block.spans.first().fmt.sizeRel, 0.001f)
    }

    @Test
    fun aFirstLetterFloatedLeftIsADropCap() {
        val m = parseBookSection("<style>p.d::first-letter{float:left;font-size:3.5em}</style><p class='d'>“It was a long road.”</p>")
        val block = m.blocks.single() as TextBlock
        assertEquals(2, block.dropLength)
    }

    @Test
    fun aBigFirstLetterThatIsNotFloatedStaysInItsLine() {
        val m = parseBookSection("<style>p.d::first-letter{font-size:3em}</style><p class='d'>It was a long road.</p>")
        assertEquals(0, (m.blocks.single() as TextBlock).dropLength)
    }

    @Test
    fun theRestOfADropCapParagraphKeepsItsPlaceInTheSpeech() {
        val m = parseBookSection("<style>p.d::first-letter{float:left;font-size:3.5em}</style><p class='d'>It was a long road.</p>")
        val block = m.blocks.single() as TextBlock
        val rest = block.slice(block.dropLength)
        assertEquals("t was a long road.", rest.text)
        assertEquals(0, rest.dropLength)
        assertEquals(1, rest.speechStart)
    }

    @Test
    fun theReadingOfARubyWordIsKeptBesideTheWordNotInTheText() {
        val m = parseBookSection("<p>A <ruby>漢字<rp>(</rp><rt>かんじ</rt><rp>)</rp></ruby> word.</p>")
        val block = m.blocks.single() as TextBlock
        assertEquals("A 漢字 word.", block.text)
        assertEquals("A 漢字 word.", m.speech)
        val marked = block.spans.single { it.fmt.ruby != null }
        assertEquals("かんじ", marked.fmt.ruby)
        assertEquals("漢字", block.text.substring(marked.start, marked.end))
    }

    @Test
    fun eachPartOfARubyWordKeepsItsOwnReading() {
        val m = parseBookSection("<p><ruby>漢<rt>かん</rt>字<rt>じ</rt></ruby></p>")
        val block = m.blocks.single() as TextBlock
        assertEquals("漢字", block.text)
        assertEquals(listOf("かん", "じ"), block.spans.mapNotNull { it.fmt.ruby })
    }

    @Test
    fun twoRubyWordsInARowKeepTheirOwnReadings() {
        val m = parseBookSection("<p><ruby>人<rt>ひと</rt></ruby><ruby>人<rt>びと</rt></ruby></p>")
        val block = m.blocks.single() as TextBlock
        assertEquals("人人", block.text)
        assertEquals(listOf("ひと", "びと"), block.spans.mapNotNull { it.fmt.ruby })
        assertEquals(listOf(0 to 1, 1 to 2), block.spans.map { it.start to it.end })
    }

    @Test
    fun theSameReadingTwiceInARowIsNotMergedIntoOneSpan() {
        val m = parseBookSection("<p><ruby>人<rt>ひと</rt></ruby><ruby>人<rt>ひと</rt></ruby></p>")
        val block = m.blocks.single() as TextBlock
        assertEquals(2, block.spans.count { it.fmt.ruby == "ひと" })
    }

    @Test
    fun rubyTextContainersAndWhitespaceBetweenPartsStayOutOfTheBase() {
        val m = parseBookSection("<p><ruby>\n  漢<rt>かん</rt>\n  字<rt>じ</rt><rtc>annotation</rtc>\n</ruby></p>")
        val block = m.blocks.single() as TextBlock
        assertEquals("漢字", block.text)
        assertEquals(listOf("かん", "じ"), block.spans.mapNotNull { it.fmt.ruby })
    }

    @Test
    fun aBlockThatOpensWithRubyKnowsWhereItCameFrom() {
        val m = parseBookSection("<div><p>前</p><p><ruby>漢<rt>かん</rt></ruby>字</p></div>")
        val blocks = m.blocks.filterIsInstance<TextBlock>()
        assertEquals(2, blocks.size)
        assertTrue(blocks.all { it.path != null })
        assertTrue(blocks[1].path!!.endsWith("p[2]"))
    }
}
