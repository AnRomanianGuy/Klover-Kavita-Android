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
}
