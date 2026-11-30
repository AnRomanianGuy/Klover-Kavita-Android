package com.romanianguy.klover.data.prefs

import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.preferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsMappingTest {
    @Test
    fun aFreshInstallGetsEveryDefault() {
        assertEquals(AppSettings(), preferencesOf().toAppSettings())
    }

    @Test
    fun mangaDexCoversStartAtPagesOnlyAndComeBack() {
        assertEquals(MangaDexCovers.Pages, preferencesOf().toAppSettings().mangaDexCovers)
        val prefs = mutablePreferencesOf().apply { this[PrefKeys.MANGADEX_COVERS] = MangaDexCovers.Always.name }
        assertEquals(MangaDexCovers.Always, prefs.toAppSettings().mangaDexCovers)
    }

    @Test
    fun storedValuesComeBack() {
        val prefs = mutablePreferencesOf().apply {
            this[PrefKeys.ACCENT] = Accent.Rose.name
            this[PrefKeys.AMOLED] = true
            this[PrefKeys.PAGE_TURN] = PageTurn.Fade.name
            this[PrefKeys.BOOK_MARGIN_DP] = 40
            this[PrefKeys.INVERT_TAP_ZONES] = true
            this[PrefKeys.GUIDED_VIEW] = true
            this[PrefKeys.OUTLINE_PANELS] = true
        }
        val settings = prefs.toAppSettings()
        assertEquals(Accent.Rose, settings.accent)
        assertTrue(settings.amoled)
        assertEquals(PageTurn.Fade, settings.pageTurn)
        assertEquals(40, settings.bookMarginDp)
        assertTrue(settings.invertTapZones)
        assertTrue(settings.guidedView)
        assertTrue(settings.outlinePanels)
    }

    @Test
    fun anUnknownEnumNameFallsBackToTheDefault() {
        val prefs = preferencesOf(PrefKeys.THEME to "Solarized", PrefKeys.READER_BACKGROUND to "Plaid")
        val settings = prefs.toAppSettings()
        assertEquals(ThemeMode.System, settings.themeMode)
        assertEquals(ReaderBackground.Black, settings.readerBackground)
    }

    @Test
    fun outOfRangeNumbersAreClamped() {
        val prefs = preferencesOf(PrefKeys.FONT_SCALE to 9f, PrefKeys.BOOK_LINE_SPACING to 0.1f)
        val settings = prefs.toAppSettings()
        assertEquals(2.2f, settings.bookFontScale, 0f)
        assertEquals(1.2f, settings.bookLineSpacing, 0f)
    }

    @Test
    fun marginsThatWereNamedStepsKeepTheirSize() {
        assertEquals(16, preferencesOf(PrefKeys.BOOK_MARGINS to "Narrow").toAppSettings().bookMarginDp)
        assertEquals(28, preferencesOf(PrefKeys.BOOK_MARGINS to "Normal").toAppSettings().bookMarginDp)
        assertEquals(48, preferencesOf(PrefKeys.BOOK_MARGINS to "Wide").toAppSettings().bookMarginDp)
        assertEquals(20, preferencesOf(PrefKeys.BOOK_MARGINS to "Wide", PrefKeys.BOOK_MARGIN_DP to 20).toAppSettings().bookMarginDp)
    }

    @Test
    fun bookLayoutNumbersAreClamped() {
        val prefs = preferencesOf(
            PrefKeys.BOOK_MARGIN_DP to 500,
            PrefKeys.BOOK_TOP_PAD to -4,
            PrefKeys.BOOK_BOTTOM_PAD to 900,
            PrefKeys.BOOK_LETTER_SPACING to 3f,
            PrefKeys.BOOK_WORD_SPACING to 9f,
        )
        val settings = prefs.toAppSettings()
        assertEquals(72, settings.bookMarginDp)
        assertEquals(0, settings.bookTopPadDp)
        assertEquals(80, settings.bookBottomPadDp)
        assertEquals(0.12f, settings.bookLetterSpacing, 0f)
        assertEquals(0.5f, settings.bookWordSpacing, 0f)
    }

    @Test
    fun upgradedInstallsThatTurnedDynamicColorOffKeepAFixedAccent() {
        val prefs = preferencesOf(PrefKeys.DYNAMIC_LEGACY to false)
        assertEquals(Accent.Clover, prefs.toAppSettings().accent)
        assertEquals(Accent.Wallpaper, preferencesOf(PrefKeys.DYNAMIC_LEGACY to true).toAppSettings().accent)
    }

    @Test
    fun anInfoBarSurvivesItsMask() {
        for (mask in 0..15) assertEquals(mask, InfoBar.of(mask).toMask())
        assertEquals(InfoBar(title = true, clock = true), InfoBar.of(9))
        assertTrue(!InfoBar().any)
    }

    @Test
    fun eachKindOfReaderKeepsItsOwnInfoBar() {
        val prefs = preferencesOf(PrefKeys.INFO_BAR_BOOK to 15, PrefKeys.INFO_BAR_WEBTOON to 2)
        val settings = prefs.toAppSettings()
        assertEquals(InfoBar(true, true, true, true), settings.infoBar(InfoBarKind.Book))
        assertEquals(InfoBar(progress = true), settings.infoBar(InfoBarKind.Webtoon))
        assertTrue(!settings.infoBar(InfoBarKind.Pdf).any)
        assertTrue(!settings.infoBar(InfoBarKind.Pages).any)
    }

    @Test
    fun theFirstSharedInfoBarCarriesOverToEveryKindUntilItIsChanged() {
        val prefs = mutablePreferencesOf().apply {
            this[PrefKeys.LEGACY_FOOTER_CLOCK] = true
            this[PrefKeys.LEGACY_FOOTER_TITLE] = true
            this[PrefKeys.INFO_BAR_PDF] = 0
        }
        val settings = prefs.toAppSettings()
        val shared = InfoBar(title = true, clock = true)
        assertEquals(shared, settings.infoBar(InfoBarKind.Book))
        assertEquals(shared, settings.infoBar(InfoBarKind.Pages))
        assertEquals(shared, settings.infoBar(InfoBarKind.Webtoon))
        assertTrue(!settings.infoBar(InfoBarKind.Pdf).any)
    }

    @Test
    fun everyKindHasItsOwnPreferenceKey() {
        assertEquals(InfoBarKind.entries.size, InfoBarKind.entries.map { infoBarKey(it).name }.toSet().size)
    }
}
