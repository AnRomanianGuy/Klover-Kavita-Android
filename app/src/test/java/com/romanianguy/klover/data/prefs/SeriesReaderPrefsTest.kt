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
        val guessed = effectiveReaderSettings(general, SeriesReaderPrefs(), 0, ContentGuess())
        assertEquals(ReadingDirection.RightToLeft, guessed.readingDirection)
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

    @Test
    fun aSeriesBookLookIsWrittenReadBackAndWinsOverTheGeneralOne() {
        val look = mapOf(PrefKeys.FONT_SCALE.name to "1.4", PrefKeys.BOOK_FONT.name to "Mono", PrefKeys.BOOK_FONT_FILE.name to "")
        val prefs = SeriesReaderPrefs(direction = ReadingDirection.LeftToRight, book = look)
        assertFalse(prefs.isEmpty)
        assertEquals(prefs, SeriesReaderPrefs.decode(prefs.encode()))
        val own = effectiveReaderSettings(general, prefs, 0)
        assertEquals(1.4f, own.bookFontScale, 0f)
        assertEquals(BookFont.Mono, own.bookFont)
        assertEquals(general.bookLineSpacing, own.bookLineSpacing, 0f)
    }

    @Test
    fun theDyslexiaFriendlyFontIsKeptForASeriesAndAnUnknownOneFallsBack() {
        val prefs = SeriesReaderPrefs(book = mapOf(PrefKeys.BOOK_FONT.name to "Dyslexic", PrefKeys.BOOK_FONT_FILE.name to ""))
        assertEquals(BookFont.Dyslexic, effectiveReaderSettings(general, SeriesReaderPrefs.decode(prefs.encode()), 0).bookFont)
        // a font name from a newer version that this one does not know leaves the general choice alone
        val unknown = SeriesReaderPrefs(book = mapOf(PrefKeys.BOOK_FONT.name to "Handwriting"))
        assertEquals(general.bookFont, effectiveReaderSettings(general, unknown, 0).bookFont)
    }

    @Test
    fun aBookLookOnlyEverHoldsTheLookSettings() {
        val decoded = SeriesReaderPrefs.decode("-,-,-,-,-,-,-,-,book_font_scale=1.3;book_justify=0;nonsense")
        assertEquals(mapOf("book_font_scale" to "1.3"), decoded.book)
    }

    @Test
    fun startingASeriesLookFromTheCurrentOneChangesNothing() {
        val custom = general.copy(
            bookFontScale = 1.3f, bookMarginDp = 40, bookWeight = BookWeight.Light, bookFontFile = "Lora.ttf",
            bookLetterSpacing = 0.06f, bookWordSpacing = 0.25f,
        )
        assertEquals(custom, custom.withBookLook(bookLookOf(custom)))
        assertEquals(general, general.withBookLook(emptyMap()))
        // the word spacing travels through the saved text as well
        val saved = SeriesReaderPrefs.decode(SeriesReaderPrefs(book = bookLookOf(custom)).encode())
        assertEquals(0.25f, general.withBookLook(saved.book).bookWordSpacing, 0f)
    }

    @Test
    fun aBookLookThatDoesNotParseOrIsOutOfRangeIsHandledGently() {
        val own = general.withBookLook(mapOf(PrefKeys.FONT_SCALE.name to "huge", PrefKeys.BOOK_MARGIN_DP.name to "900"))
        assertEquals(general.bookFontScale, own.bookFontScale, 0f)
        assertEquals(72, own.bookMarginDp)
    }

    @Test
    fun forgettingTheBookLookKeepsTheOtherChoices() {
        val prefs = SeriesReaderPrefs(trim = true, book = mapOf(PrefKeys.FONT_SCALE.name to "1.2"))
        assertEquals(SeriesReaderPrefs(trim = true), prefs.withoutBook())
        assertTrue(SeriesReaderPrefs(book = mapOf(PrefKeys.FONT_SCALE.name to "1.2")).withoutBook().isEmpty)
    }
}
