package com.romanianguy.klover.ui.reader.book

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookNotesTest {
    private fun links(html: String) =
        parseBookSection(html).blocks.filterIsInstance<TextBlock>().flatMap { b -> b.spans.mapNotNull { it.fmt.link } }

    @Test
    fun aMarkInASuperscriptOrWithANumberIsAFootnoteMark() {
        val found = links("""<p>One<sup><a href="#n1">1</a></sup> two<a href="#n2">[2]</a> three<a href="#n3">*</a>.</p>""")
        assertEquals(listOf("n1", "n2", "n3"), found.map { it.anchor })
        assertTrue(found.all { it.note })
    }

    @Test
    fun aMarkedUpNoteRefCountsWhateverItSays() {
        val found = links("""<p>See <a epub:type="noteref" href="#a">the source</a> and <a role="doc-noteref" href="#b">here</a>.</p>""")
        assertTrue(found.all { it.note })
    }

    @Test
    fun anOrdinaryLinkToAnIdIsNotAFootnoteMark() {
        val found = links("""<p>Back to the <a href="#contents">table of contents</a>.</p>""")
        assertEquals("contents", found.single().anchor)
        assertFalse(found.single().note)
    }

    @Test
    fun aLinkKavitaRewroteKeepsItsSectionAndItsPart() {
        val found = links("""<p>x<sup><a kavita-page="3" kavita-part="fn9" href="javascript:void(0)">9</a></sup></p>""")
        assertEquals(3, found.single().section)
        assertEquals("fn9", found.single().anchor)
        assertTrue(found.single().note)
    }

    @Test
    fun shortBlocksWithAnIdAreTheNotes() {
        val html = """<p>Text<sup><a href="#n1">1</a></sup></p><aside id="n1"><p>A short note.</p></aside><h2 id="top">Heading</h2>"""
        val m = parseBookSection(html)
        assertEquals("A short note.", m.notes["n1"])
        // a heading is a place to go, not a note
        assertNull(m.notes["top"])
    }

    @Test
    fun anAnchorInsideAParagraphOpensThatParagraph() {
        val m = parseBookSection("""<p><a id="fn2" href="#r2">2</a> The note text lives here.</p>""")
        assertEquals("2 The note text lives here.", m.notes["fn2"])
    }

    @Test
    fun aHugeBlockIsNotTakenForANote() {
        val long = "word ".repeat(400)
        val m = parseBookSection("""<div id="chapter"><p>$long</p></div>""")
        assertNull(m.notes["chapter"])
    }

    @Test
    fun aNoteInAnotherSectionCanBeFoundFromItsText() {
        val html = """<section><p id="n5">Over here.</p></section>"""
        assertEquals("Over here.", noteIn(html, "n5"))
        assertNull(noteIn(html, "missing"))
    }
}
