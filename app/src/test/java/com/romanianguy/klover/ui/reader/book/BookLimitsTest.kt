package com.romanianguy.klover.ui.reader.book

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// values a book can put in its CSS that would break the layout if they went through as they are
class BookLimitsTest {
    private fun first(html: String) = parseBookSection(html).blocks.filterIsInstance<TextBlock>().first()

    @Test
    fun anythingThatIsNotANumberIsIgnored() {
        val t = first("<p style='font-size:NaNem;margin-left:Infinitypx;letter-spacing:NaNem;text-indent:Infinityem'>x</p>")
        assertEquals(1f, t.scale, 0f)
        assertEquals(0f, t.box.leftEm, 0f)
        assertTrue(t.spans.all { it.fmt.spacing == 0f })
        assertNull(t.box.firstEm)
    }

    @Test
    fun lengthsAreFiniteAndBounded() {
        assertNull(lengthEm("NaNpx"))
        assertNull(lengthEm("Infinityem"))
        assertNull(lengthEm("1e400px"))
        assertEquals(100f, lengthEm("99999em")!!, 0f)
        assertEquals(-100f, lengthEm("-99999em")!!, 0f)
    }

    @Test
    fun nestedFontSizesStopGrowing() {
        val html = "<div style='font-size:300%'>".repeat(12) + "<p>x</p>"
        assertTrue(first(html).scale <= 4f)
    }

    @Test
    fun nestedSmallTextStopsShrinking() {
        val html = "<p>" + "<small>".repeat(40) + "x</p>"
        assertTrue(first(html).spans.all { it.fmt.sizeRel >= 0.3f })
    }

    @Test
    fun aHugeMarginIsCappedSoTheTextStaysOnThePage() {
        assertTrue(first("<p style='margin-left:9999em;margin-right:9999em'>x</p>").box.let { it.leftEm <= 12f && it.rightEm <= 12f })
    }

    @Test
    fun hugeLetterSpacingIsCapped() {
        val t = first("<p><span style='letter-spacing:50em'>x</span><span style='letter-spacing:-50em'>y</span></p>")
        assertTrue(t.spans.all { it.fmt.spacing in -0.2f..1.5f })
    }
}
