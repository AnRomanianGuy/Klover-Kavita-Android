package com.romanianguy.klover.ui.reader.book

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BookScrollTest {
    private val html = """
        <div class="chapter">
          <h2>Title</h2>
          <p>First paragraph of the section.</p>
          <p id="mid">Second, with an <i>inner</i> part.</p>
          <div><p>Third, nested deeper.</p><p>Fourth, next to it.</p></div>
          <p>Fifth and last.</p>
        </div>
    """.trimIndent()

    private val model = parseBookSection(html)

    private fun block(text: String) = model.blocks.filterIsInstance<TextBlock>().first { it.text.startsWith(text) }

    @Test
    fun everyBlockKnowsWhereItsElementStands() {
        assertEquals("//BODY/DIV[1]/P[1]", block("First").path)
        assertEquals("//BODY/DIV[1]/P[3]", block("Fifth").path)
        assertEquals("//BODY/DIV[1]/DIV[1]/P[2]", block("Fourth").path)
        assertEquals("//BODY/DIV[1]/H2[1]", block("Title").path)
    }

    @Test
    fun anElementWithAnIdIsNamedByIt() {
        assertEquals("//*[@id=\"mid\"]", block("Second").path)
    }

    @Test
    fun aPlaceComesBackAsTheSameBlock() {
        val texts = model.blocks.filterIsInstance<TextBlock>()
        for (b in texts) {
            val id = scrollIdAt(model, b.speechStart + 2)
            val back = id?.let { speechOfScrollId(model, it) }
            assertEquals(b.speechStart, back)
        }
    }

    @Test
    fun aPathWithMoreElementsRoundTheBookCountsByItsEnd() {
        val web = "//BODY/DIV[1]/APP-ROOT[1]/DIV[2]/DIV[1]/DIV[1]/P[3]"
        assertEquals(block("Fifth").speechStart, speechOfScrollId(model, web))
    }

    @Test
    fun aPathToSomethingInsideABlockCountsAsTheBlock() {
        assertEquals(block("Fourth").speechStart, speechOfScrollId(model, "//BODY/DIV[1]/DIV[1]/P[2]/SPAN[1]"))
        assertEquals(block("Second").speechStart, speechOfScrollId(model, "id(\"mid\")/I[1]"))
    }

    @Test
    fun anIdIsTheSameInEitherWriting() {
        assertEquals(stepsOf("//*[@id=\"mid\"]"), stepsOf("id(\"mid\")"))
        assertEquals(block("Second").speechStart, speechOfScrollId(model, "id(\"mid\")"))
    }

    @Test
    fun aPathThatFitsNothingGivesNoPlace() {
        assertNull(speechOfScrollId(model, "//BODY/TABLE[4]/TR[2]/TD[1]"))
        assertNull(speechOfScrollId(model, "//*[@id=\"gone\"]"))
        assertNull(speechOfScrollId(model, "//BODY"))
        assertNull(speechOfScrollId(model, ""))
    }

    @Test
    fun aSectionWithoutBlocksHasNoPlace() {
        val empty = parseBookSection("<div></div>")
        assertNull(scrollIdAt(empty, 0))
        assertNotNull(scrollIdAt(model, 0))
    }
}
