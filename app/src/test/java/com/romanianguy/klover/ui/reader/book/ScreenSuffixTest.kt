package com.romanianguy.klover.ui.reader.book

import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenSuffixTest {
    @Test
    fun aSectionOfOneScreenShowsNothing() {
        assertEquals("", screenSuffix(0, 1))
    }

    @Test
    fun aLongerSectionShowsTheScreenAndTheCount() {
        assertEquals("  ·  1 / 4", screenSuffix(0, 4))
        assertEquals("  ·  4 / 4", screenSuffix(3, 4))
    }
}
