package com.romanianguy.klover.ui.reader.book

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookPaletteTest {
    private fun contrast(a: Color, b: Color): Float {
        val la = a.luminance() + 0.05f
        val lb = b.luminance() + 0.05f
        return if (la > lb) la / lb else lb / la
    }

    @Test
    fun theWordStaysReadableOnAVividDarkPalette() {
        val page = Color(0xFF1A0A0B)
        val text = Color(0xFFFFD9E2)
        val palette = appPalette(page, text, Color(0xFFFFB1C8))
        assertTrue(contrast(text, palette.selection) >= 7f)
        assertTrue(contrast(text, palette.word) >= 3.9f)
        assertNotEquals(palette.selection, palette.word)
    }

    @Test
    fun theWordStaysReadableOnAVividLightPalette() {
        val page = Color(0xFFFFF8F7)
        val text = Color(0xFF22191B)
        val palette = appPalette(page, text, Color(0xFF9C4058))
        assertTrue(contrast(text, palette.selection) >= 7f)
        assertTrue(contrast(text, palette.word) >= 3.9f)
        assertNotEquals(palette.selection, palette.word)
    }

    @Test
    fun aBrightAccentOnALightPageBacksOffUntilTheTextIsReadable() {
        val page = Color(0xFFFFFFFF)
        val text = Color(0xFF3A3A3A)
        val palette = appPalette(page, text, Color(0xFFFF2D95))
        assertTrue(contrast(text, palette.word) >= 3.9f)
    }
}
