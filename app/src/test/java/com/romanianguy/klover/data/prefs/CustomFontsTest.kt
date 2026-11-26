package com.romanianguy.klover.data.prefs

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomFontsTest {
    @Test
    fun onlyTtfAndOtfAreAccepted() {
        assertEquals("Lora.ttf", safeFontName("Lora.ttf"))
        assertEquals("Lora Bold.otf", safeFontName("Lora Bold.OTF"))
        assertNull(safeFontName("notes.txt"))
        assertNull(safeFontName("font"))
        assertNull(safeFontName(null))
    }

    @Test
    fun theNameKeepsNothingThatCouldEscapeTheFolder() {
        assertEquals("evil.ttf", safeFontName("../../evil.ttf"))
        assertEquals("ab.ttf", safeFontName("a:b?.ttf"))
        assertNull(safeFontName("///.ttf"))
    }

    @Test
    fun theLabelDropsTheExtension() {
        assertEquals("Lora Bold", fontLabel("Lora Bold.ttf"))
    }

    @Test
    fun aCopyStopsAtTheLimit() {
        val data = ByteArray(1000)
        val within = ByteArrayOutputStream()
        assertTrue(copyWithin(ByteArrayInputStream(data), within, 1000))
        assertEquals(1000, within.size())
        assertFalse(copyWithin(ByteArrayInputStream(data), ByteArrayOutputStream(), 999))
    }
}
