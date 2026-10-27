package com.romanianguy.klover.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesReaderPrefsTest {
    private val general = AppSettings()

    @Test
    fun aNewSeriesHasNoChoices() {
        assertTrue(SeriesReaderPrefs().isEmpty)
        assertTrue(SeriesReaderPrefs.decode(null).isEmpty)
        assertTrue(SeriesReaderPrefs.decode("").isEmpty)
    }

    @Test
    fun whatIsWrittenIsReadBack() {
        val prefs = SeriesReaderPrefs(
            ReadingDirection.RightToLeft,
            PageMode.Double,
            ReadingStyle.Webtoon,
            DoubleTapZoom.Close,
        )
        assertEquals(prefs, SeriesReaderPrefs.decode(prefs.encode()))
        val partial = SeriesReaderPrefs(direction = ReadingDirection.LeftToRight)
        assertEquals("LeftToRight,-,-,-,-,-,-,-", partial.encode())
        assertEquals(partial, SeriesReaderPrefs.decode(partial.encode()))
    }

    @Test
    fun theImageChoicesAreWrittenAndReadBack() {
        val prefs = SeriesReaderPrefs(trim = true, autoContrast = false, contrast = 25, brightness = -10)
        assertEquals("-,-,-,-,1,0,25,-10", prefs.encode())
        assertEquals(prefs, SeriesReaderPrefs.decode(prefs.encode()))
        assertFalse(prefs.isEmpty)
        assertTrue(prefs.withoutImage().isEmpty)
    }

    @Test
    fun aSaveFromBeforeTheImageChoicesStillReadsBack() {
        val old = SeriesReaderPrefs.decode("RightToLeft,Double,Webtoon,Close")
        assertEquals(ReadingDirection.RightToLeft, old.direction)
        assertEquals(DoubleTapZoom.Close, old.zoom)
        assertNull(old.trim)
        assertNull(old.contrast)
    }

    @Test
    fun anOutOfRangeTouchUpIsPulledBackIn() {
        val read = SeriesReaderPrefs.decode("-,-,-,-,-,-,900,-900")
        assertEquals(CONTRAST_RANGE, read.contrast)
        assertEquals(-BRIGHTNESS_RANGE, read.brightness)
    }

    @Test
    fun detectionTurnsASeriesIntoAWebtoonButNeverBackToPages() {
        val strips = ContentGuess(style = ReadingStyle.Webtoon)
        assertEquals(ReadingStyle.Webtoon, effectiveReaderSettings(general, SeriesReaderPrefs(), 0, strips).readingStyle)
        assertEquals(
            ReadingStyle.Pages,
            effectiveReaderSettings(general, SeriesReaderPrefs(style = ReadingStyle.Pages), 0, strips).readingStyle,
        )
        val webtoonByDefault = general.copy(readingStyle = ReadingStyle.Webtoon)
        assertEquals(
            ReadingStyle.Webtoon,
            effectiveReaderSettings(webtoonByDefault, SeriesReaderPrefs(), 0, ContentGuess(style = null)).readingStyle,
        )
        assertEquals(
            ReadingStyle.Pages,
            effectiveReaderSettings(general.copy(autoDirection = false), SeriesReaderPrefs(), 0, strips).readingStyle,
        )
    }

    @Test
    fun whatTheSeriesLooksLikeBeatsTheLibraryDirection() {
        val ltr = ContentGuess(direction = ReadingDirection.LeftToRight)
        assertEquals(ReadingDirection.LeftToRight, effectiveReaderSettings(general, SeriesReaderPrefs(), 0, ltr).readingDirection)
        assertEquals(ReadingDirection.RightToLeft, effectiveReaderSettings(general, SeriesReaderPrefs(), 0, ContentGuess()).readingDirection)
    }

    @Test
    fun theImageChoicesComeFromTheSeriesThenTheDefaults() {
        val defaults = general.copy(imageTrim = true, imageAutoContrast = true)
        val own = effectiveReaderSettings(defaults, SeriesReaderPrefs(trim = false, contrast = 20), 0)
        assertFalse(own.imageTrim)
        assertTrue(own.imageAutoContrast)
        assertEquals(20, own.imageContrast)
        assertEquals(0, own.imageBrightness)
    }

    @Test
    fun anUnreadableValueIsNoChoiceRatherThanACrash() {
        val decoded = SeriesReaderPrefs.decode("Sideways,Triple,Pages")
        assertNull(decoded.direction)
        assertNull(decoded.pageMode)
        assertEquals(ReadingStyle.Pages, decoded.style)
        assertNull(decoded.zoom)
    }

    @Test
    fun libraryTypesHaveTheirUsualDirection() {
        assertEquals(ReadingDirection.RightToLeft, defaultDirectionFor(0)) // manga
        assertEquals(ReadingDirection.LeftToRight, defaultDirectionFor(1)) // comics
        assertEquals(ReadingDirection.LeftToRight, defaultDirectionFor(5)) // comic vine
        assertNull(defaultDirectionFor(2)) // books
        assertNull(defaultDirectionFor(null))
    }

    @Test
    fun theLibraryDefaultAppliesWhenTheSeriesHasNoChoice() {
        val manga = effectiveReaderSettings(general, SeriesReaderPrefs(), libraryType = 0)
        assertEquals(ReadingDirection.RightToLeft, manga.readingDirection)
        val comic = effectiveReaderSettings(general, SeriesReaderPrefs(), libraryType = 1)
        assertEquals(ReadingDirection.LeftToRight, comic.readingDirection)
    }

    @Test
    fun aChoiceForTheSeriesBeatsTheLibraryDefault() {
        val picked = SeriesReaderPrefs(direction = ReadingDirection.LeftToRight)
        assertEquals(
            ReadingDirection.LeftToRight,
            effectiveReaderSettings(general, picked, libraryType = 0).readingDirection,
        )
    }

    @Test
    fun withDirectionByLibraryOffTheGeneralSettingIsUsed() {
        val fixed = general.copy(autoDirection = false, readingDirection = ReadingDirection.LeftToRight)
        assertEquals(
            ReadingDirection.LeftToRight,
            effectiveReaderSettings(fixed, SeriesReaderPrefs(), libraryType = 0).readingDirection,
        )
        // A series' own choice still wins
        val picked = SeriesReaderPrefs(direction = ReadingDirection.RightToLeft)
        assertEquals(
            ReadingDirection.RightToLeft,
            effectiveReaderSettings(fixed, picked, libraryType = 1).readingDirection,
        )
    }

    @Test
    fun booksFallBackToTheGeneralDirection() {
        val rtl = general.copy(readingDirection = ReadingDirection.RightToLeft)
        assertEquals(
            ReadingDirection.RightToLeft,
            effectiveReaderSettings(rtl, SeriesReaderPrefs(), libraryType = 2).readingDirection,
        )
    }

    @Test
    fun theOtherChoicesOverrideTheGeneralOnesOnlyForTheirSeries() {
        val picked = SeriesReaderPrefs(
            pageMode = PageMode.Single,
            style = ReadingStyle.Webtoon,
            zoom = DoubleTapZoom.Gentle,
        )
        val effective = effectiveReaderSettings(general, picked, libraryType = 1)
        assertEquals(PageMode.Single, effective.pageMode)
        assertEquals(ReadingStyle.Webtoon, effective.readingStyle)
        assertEquals(DoubleTapZoom.Gentle, effective.doubleTapZoom)
        // A series with no choices follows the general settings
        val untouched = effectiveReaderSettings(general, SeriesReaderPrefs(), libraryType = 1)
        assertEquals(general.pageMode, untouched.pageMode)
        assertEquals(general.readingStyle, untouched.readingStyle)
        assertEquals(general.doubleTapZoom, untouched.doubleTapZoom)
        assertFalse(untouched.readingStyle == ReadingStyle.Webtoon)
    }
}
