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
        assertEquals("//body/div[1]/p[1]", block("First").path)
        assertEquals("//body/div[1]/p[3]", block("Fifth").path)
        assertEquals("//body/div[1]/div[1]/p[2]", block("Fourth").path)
        assertEquals("//body/div[1]/h2[1]", block("Title").path)
    }

    @Test
    fun anElementWithAnIdIsNamedByIt() {
        assertEquals("id(\"mid\")", block("Second").path)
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
        val web = "//body/div[1]/app-root[1]/div[2]/div[1]/div[1]/p[3]"
        assertEquals(block("Fifth").speechStart, speechOfScrollId(model, web))
    }

    @Test
    fun aPathToSomethingInsideABlockCountsAsTheBlock() {
        assertEquals(block("Fourth").speechStart, speechOfScrollId(model, "//body/div[1]/div[1]/p[2]/span[1]"))
        assertEquals(block("Second").speechStart, speechOfScrollId(model, "id(\"mid\")/I[1]"))
    }

    @Test
    fun anIdIsTheSameInEitherWriting() {
        assertEquals(stepsOf("//*[@id=\"mid\"]"), stepsOf("id(\"mid\")"))
        assertEquals(listOf("#mid", "I[1]"), stepsOf("id(\"mid\")/i[1]"))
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

    @Test
    fun theBodyKavitaWrapsTheBookInIsLeftOutLikeTheWebReaderDoes() {
        val wrapped = parseBookSection(
            "<div class=\"body\"><style>p{margin:0}</style><p>One</p><p>Two</p><div><p>Three</p></div></div>",
        )
        val paths = wrapped.blocks.filterIsInstance<TextBlock>().map { it.path }
        assertEquals(listOf("//body/p[1]", "//body/p[2]", "//body/div[1]/p[1]"), paths)
    }

    @Test
    fun anIdAboveTheElementNamesTheWholePath() {
        val ids = parseBookSection("<div id=\"a\"><p>One</p><p>Two <i>x</i></p></div>")
        assertEquals(listOf("id(\"a\")/p[1]", "id(\"a\")/p[2]"), ids.blocks.filterIsInstance<TextBlock>().map { it.path })
        val two = ids.blocks.filterIsInstance<TextBlock>()[1].speechStart
        assertEquals(two, speechOfScrollId(ids, "id(\"a\")/p[2]/i[1]"))
    }
}
