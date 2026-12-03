package com.romanianguy.klover.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.romanianguy.klover.BuildConfig
import com.romanianguy.klover.data.backup.PrefEntry
import com.romanianguy.klover.data.backup.putEntries
import com.romanianguy.klover.data.backup.toEntries
import com.romanianguy.klover.data.repo.LibrarySort
import com.romanianguy.klover.data.session.AccountStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.ConcurrentHashMap

private val Context.settingsStore by preferencesDataStore(name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() })

enum class ThemeMode { System, Light, Dark }

enum class Accent(val seed: Int?) {
    Wallpaper(null),
    Custom(0xFF3B8D5A.toInt()),
    Clover(0xFF3B8D5A.toInt()),
    Ocean(0xFF1E6FB8.toInt()),
    Violet(0xFF6B4EC7.toInt()),
    Rose(0xFFC2456B.toInt()),
    Amber(0xFFB8741A.toInt()),
    Teal(0xFF11807F.toInt()),
    Graphite(0xFF5F6670.toInt()),
}

enum class CornerStyle(val scale: Float) { Sharp(0.35f), Standard(1f), Round(1.5f) }

enum class AppFont { Default, Serif, Mono }

enum class TextScale(val factor: Float) { Small(0.9f), Default(1f), Large(1.15f), Huge(1.3f) }

enum class ContrastLevel(val level: Double) { Standard(0.0), Medium(0.5), High(1.0) }

enum class NavLabels { Selected, Always, Never }

enum class GridSpacing(val dp: Int) { Compact(6), Normal(12), Relaxed(20) }

enum class CoverSize(val minWidthDp: Int) { Small(100), Medium(120), Large(160) }

enum class MotionStyle { Bouncy, Calm, Reduced }

enum class StartTab { Home, Library, WantToRead }

enum class TapZoneSize(val edge: Float) { Narrow(0.2f), Normal(0.3f), Wide(0.4f) }

enum class ReadingDirection { LeftToRight, RightToLeft }

enum class ReadingStyle { Pages, Webtoon }

enum class PageMode { Auto, Single, Double }

enum class ReaderOrientation { Auto, Portrait, Landscape }

enum class DoubleTapZoom(val scale: Float) { Gentle(2f), Normal(2.5f), Close(3.5f) }

enum class ParagraphSpacing(val em: Float?) { Book(null), Tight(0.3f), Normal(0.8f), Wide(1.4f) }

enum class ReaderBackground { Black, Dark, Paper, Theme }

enum class PageTurn { Slide, Fade, Instant, Flip }

// how readily a volume's cover is swapped for the one MangaDex has: never, only when Kavita's is a page of the manga, always
enum class MangaDexCovers { Off, Pages, Always }

// Dyslexic is OpenDyslexic, a typeface made to be easier to read with dyslexia (res/font, SIL Open Font License)
enum class BookFont { Serif, Sans, Mono, Dyslexic }

enum class BookTheme { App, Paper, Sepia, Dark, Black, Custom }

// each kind of reader keeps its own info bar
enum class InfoBarKind { Book, Pdf, Pages, Webtoon }

// what one reader's info bar shows
data class InfoBar(
    val title: Boolean = false,
    val progress: Boolean = false,
    val battery: Boolean = false,
    val clock: Boolean = false,
) {
    val any: Boolean get() = title || progress || battery || clock

    fun toMask(): Int = (if (title) 1 else 0) or (if (progress) 2 else 0) or (if (battery) 4 else 0) or (if (clock) 8 else 0)

    companion object {
        fun of(mask: Int) = InfoBar(mask and 1 != 0, mask and 2 != 0, mask and 4 != 0, mask and 8 != 0)
    }
}

// experimental: lay text out in columns down the page, running from the right (off, only for books that ask for it, all text)
enum class VerticalText { Off, Books, All }

// experimental: how English looks in vertical text (letters upright one under another, words upright one under another,
// or turned on its side)
enum class VerticalEnglish { Letters, Words, Sideways }

enum class BookWeight(val value: Int) { Light(300), Regular(400), Medium(500), Bold(700) }

val BOOK_MARGIN_RANGE = 8..72
val BOOK_PAD_RANGE = 0..80
val BOOK_SCALE_RANGE = 0.7f..2.2f
val BOOK_LINE_RANGE = 1.2f..2.2f
val BOOK_LETTER_SPACING_RANGE = 0f..0.12f
val BOOK_WORD_SPACING_RANGE = 0f..0.5f

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val accent: Accent = Accent.Wallpaper,
    val amoled: Boolean = false,
    val accentHue: Float = 150f,
    val contrast: ContrastLevel = ContrastLevel.Standard,
    val cornerStyle: CornerStyle = CornerStyle.Standard,
    val appFont: AppFont = AppFont.Default,
    val textScale: TextScale = TextScale.Default,
    val navLabels: NavLabels = NavLabels.Selected,
    val gridSpacing: GridSpacing = GridSpacing.Normal,
    val showSubtitles: Boolean = true,
    val coverSize: CoverSize = CoverSize.Medium,
    val showProgress: Boolean = true,
    val motionStyle: MotionStyle = MotionStyle.Bouncy,
    val haptics: Boolean = true,
    val holdToPeek: Boolean = true,
    val startTab: StartTab = StartTab.Home,
    val coverFlight: Boolean = true,
    val peekBlur: Boolean = true,
    val downloadBadges: Boolean = true,
    val homeContinue: Boolean = true,
    val homeUpdated: Boolean = true,
    val homeAdded: Boolean = true,
    val librarySort: LibrarySort = LibrarySort.Name,

    val readingDirection: ReadingDirection = ReadingDirection.LeftToRight,
    val readingStyle: ReadingStyle = ReadingStyle.Pages,
    val autoDirection: Boolean = true,

    // how a comic page is drawn: the empty margin cropped, faded scans stretched, then a manual touch-up in percent.
    // Trim and auto contrast are the default for a new series; contrast and brightness are kept per series
    val imageTrim: Boolean = false,
    val imageAutoContrast: Boolean = false,
    val imageContrast: Int = 0,
    val imageBrightness: Int = 0,
    val pageMode: PageMode = PageMode.Auto,
    val readerBackground: ReaderBackground = ReaderBackground.Black,
    val coverAlone: Boolean = true,
    val tapZones: Boolean = true,
    val tapZoneSize: TapZoneSize = TapZoneSize.Normal,
    val invertTapZones: Boolean = false,
    val guidedView: Boolean = false,
    val outlinePanels: Boolean = false,
    val pageTurn: PageTurn = PageTurn.Slide,
    val showPageNumber: Boolean = false,
    val keepScreenOn: Boolean = true,
    val immersive: Boolean = true,
    val volumeKeys: Boolean = false,
    val keepZoom: Boolean = false,
    val readerBrightness: Float = 0f,
    // how much amber is laid over the page, 0 is none
    val readerWarmth: Float = 0f,
    val readerOrientation: ReaderOrientation = ReaderOrientation.Auto,
    val preloadScreens: Int = 2,
    val doubleTapZoom: DoubleTapZoom = DoubleTapZoom.Normal,

    val bookFontScale: Float = 1f,
    val bookFont: BookFont = BookFont.Serif,
    val bookLineSpacing: Float = 1.6f,
    val bookMarginDp: Int = 28,
    val bookTopPadDp: Int = 20,
    val bookBottomPadDp: Int = 28,
    val bookWeight: BookWeight = BookWeight.Regular,
    val bookLetterSpacing: Float = 0f,
    // extra space added to every space between words, in ems
    val bookWordSpacing: Float = 0f,
    // name of an imported font file; empty uses bookFont
    val bookFontFile: String = "",
    val bookJustify: Boolean = true,
    val verticalText: VerticalText = VerticalText.Off,
    val verticalEnglish: VerticalEnglish = VerticalEnglish.Letters,
    val bookTheme: BookTheme = BookTheme.App,
    val bookCustomBackground: Int = 0xFF1F2430.toInt(),
    val bookCustomText: Int = 0xFFDDE1EA.toInt(),
    val bookCustomLink: Int = 0xFF8AB4F8.toInt(),
    val tabletopMode: Boolean = true,
    val ttsSpeed: Float = 1f,
    val ttsFollow: Boolean = true,
    val ttsAutoNext: Boolean = true,
    // language code of the voice, empty to follow the book
    val ttsLanguage: String = "",
    val homeStats: Boolean = true,
    val incognito: Boolean = false,
    val bookParagraphs: ParagraphSpacing = ParagraphSpacing.Book,
    val bookIndent: Boolean = false,
    val bookHyphenate: Boolean = true,
    val bookStyles: Boolean = true,
    val infoBook: InfoBar = InfoBar(),
    val infoPdf: InfoBar = InfoBar(),
    val infoPages: InfoBar = InfoBar(),
    val infoWebtoon: InfoBar = InfoBar(),
    val seasonalEvents: Boolean = true,
    val updateCheck: Boolean = true,

    val downloadWifiOnly: Boolean = true,
    val downloadParallel: Int = 2,
    val autoDeleteRead: Boolean = false,
    val smartDownloads: Boolean = false,
    val chapterLookup: Boolean = true,
    val mangaDexCovers: MangaDexCovers = MangaDexCovers.Pages,
    val smartAhead: Int = 3,
    val smartCleanup: Boolean = true,

    val queueMarks: Boolean = true,
    val notifyNewChapters: Boolean = false,
    val notifyDownloads: Boolean = true,
    val garden: Boolean = true,
    val textCoverPlaceholder: Boolean = true,
    val mangaPageCovers: Boolean = true,
    val dataSaver: Boolean = false,
    val weeklyGoalMinutes: Int = 120,
    val autoScrollSpeed: Int = 2,
)

object PrefKeys {
    val THEME = stringPreferencesKey("theme_mode")
    val ACCENT = stringPreferencesKey("accent")
    val DYNAMIC_LEGACY = booleanPreferencesKey("dynamic_color")
    val AMOLED = booleanPreferencesKey("amoled")
    val ACCENT_HUE = floatPreferencesKey("accent_hue")
    val CONTRAST = stringPreferencesKey("contrast")
    val CORNER_STYLE = stringPreferencesKey("corner_style")
    val APP_FONT = stringPreferencesKey("app_font")
    val TEXT_SCALE = stringPreferencesKey("text_scale")
    val NAV_LABELS = stringPreferencesKey("nav_labels")
    val GRID_SPACING = stringPreferencesKey("grid_spacing")
    val SHOW_SUBTITLES = booleanPreferencesKey("show_subtitles")
    val COVER_SIZE = stringPreferencesKey("cover_size")
    val SHOW_PROGRESS = booleanPreferencesKey("show_progress")
    val MOTION = stringPreferencesKey("motion_style")
    val HAPTICS = booleanPreferencesKey("haptics")
    val HOLD_TO_PEEK = booleanPreferencesKey("hold_to_peek")
    val START_TAB = stringPreferencesKey("start_tab")
    val COVER_FLIGHT = booleanPreferencesKey("cover_flight")
    val PEEK_BLUR = booleanPreferencesKey("peek_blur")
    val DOWNLOAD_BADGES = booleanPreferencesKey("download_badges")
    val HOME_CONTINUE = booleanPreferencesKey("home_continue")
    val HOME_UPDATED = booleanPreferencesKey("home_updated")
    val HOME_ADDED = booleanPreferencesKey("home_added")
    val LIBRARY_SORT = stringPreferencesKey("library_sort")
    val TAP_ZONE_SIZE = stringPreferencesKey("tap_zone_size")
    val DOWNLOAD_PARALLEL = intPreferencesKey("download_parallel")
    val SMART_DOWNLOADS = booleanPreferencesKey("smart_downloads")
    val CHAPTER_LOOKUP = booleanPreferencesKey("chapter_lookup")
    val MANGADEX_COVERS = stringPreferencesKey("mangadex_covers")
    val QUEUE_MARKS = booleanPreferencesKey("queue_marks")
    val NOTIFY_NEW_CHAPTERS = booleanPreferencesKey("notify_new_chapters")
    val NOTIFY_DOWNLOADS = booleanPreferencesKey("notify_downloads")
    val TEXT_COVER_PLACEHOLDER = booleanPreferencesKey("text_cover_placeholder")
    val MANGA_PAGE_COVERS = booleanPreferencesKey("manga_page_covers")
    val DATA_SAVER = booleanPreferencesKey("data_saver")
    val GARDEN = booleanPreferencesKey("garden")
    val WEEKLY_GOAL = intPreferencesKey("weekly_goal_minutes")
    val AUTO_SCROLL_SPEED = intPreferencesKey("auto_scroll_speed")
    val SMART_AHEAD = intPreferencesKey("smart_ahead")
    val SMART_CLEANUP = booleanPreferencesKey("smart_cleanup")
    val AUTO_DELETE_READ = booleanPreferencesKey("auto_delete_read")

    val DIRECTION = stringPreferencesKey("reading_direction")
    val READING_STYLE = stringPreferencesKey("reading_style")
    val AUTO_DIRECTION = booleanPreferencesKey("auto_direction")
    val IMAGE_TRIM = booleanPreferencesKey("image_trim")
    val IMAGE_AUTO_CONTRAST = booleanPreferencesKey("image_auto_contrast")
    val PAGE_MODE = stringPreferencesKey("page_mode")
    val READER_BACKGROUND = stringPreferencesKey("reader_background")
    val COVER_ALONE = booleanPreferencesKey("cover_alone")
    val TAP_ZONES = booleanPreferencesKey("tap_zones")
    val INVERT_TAP_ZONES = booleanPreferencesKey("invert_tap_zones")
    val GUIDED_VIEW = booleanPreferencesKey("guided_view")
    val OUTLINE_PANELS = booleanPreferencesKey("outline_panels")
    val PAGE_TURN = stringPreferencesKey("page_turn")
    val SHOW_PAGE_NUMBER = booleanPreferencesKey("show_page_number")
    val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
    val IMMERSIVE = booleanPreferencesKey("immersive")
    val VOLUME_KEYS = booleanPreferencesKey("volume_keys")
    val KEEP_ZOOM = booleanPreferencesKey("keep_zoom")
    val READER_BRIGHTNESS = floatPreferencesKey("reader_brightness")
    val READER_WARMTH = floatPreferencesKey("reader_warmth")
    val READER_ORIENTATION = stringPreferencesKey("reader_orientation")
    val PRELOAD_SCREENS = intPreferencesKey("preload_screens")
    val DOUBLE_TAP_ZOOM = stringPreferencesKey("double_tap_zoom")
    val BOOK_PARAGRAPHS = stringPreferencesKey("book_paragraphs")
    val BOOK_INDENT = booleanPreferencesKey("book_indent")
    val BOOK_HYPHENATE = booleanPreferencesKey("book_hyphenate")
    val BOOK_STYLES = booleanPreferencesKey("book_styles")
    // the first info bar was one shared set of switches; kept to carry it over to the four below
    val LEGACY_FOOTER_TITLE = booleanPreferencesKey("book_footer_title")
    val LEGACY_FOOTER_PROGRESS = booleanPreferencesKey("book_footer_progress")
    val LEGACY_FOOTER_CLOCK = booleanPreferencesKey("book_footer_clock")
    val LEGACY_FOOTER_BATTERY = booleanPreferencesKey("book_footer_battery")
    val INFO_BAR_BOOK = intPreferencesKey("info_bar_book")
    val INFO_BAR_PDF = intPreferencesKey("info_bar_pdf")
    val INFO_BAR_PAGES = intPreferencesKey("info_bar_pages")
    val INFO_BAR_WEBTOON = intPreferencesKey("info_bar_webtoon")
    val SEASONAL_EVENTS = booleanPreferencesKey("seasonal_events")
    val UPDATE_CHECK = booleanPreferencesKey("update_check")

    val FONT_SCALE = floatPreferencesKey("book_font_scale")
    val BOOK_FONT = stringPreferencesKey("book_font")
    val BOOK_LINE_SPACING = floatPreferencesKey("book_line_spacing")
    val BOOK_MARGINS = stringPreferencesKey("book_margins")
    val BOOK_MARGIN_DP = intPreferencesKey("book_margin_dp")
    val BOOK_TOP_PAD = intPreferencesKey("book_top_pad")
    val BOOK_BOTTOM_PAD = intPreferencesKey("book_bottom_pad")
    val BOOK_WEIGHT = stringPreferencesKey("book_weight")
    val BOOK_LETTER_SPACING = floatPreferencesKey("book_letter_spacing")
    val BOOK_WORD_SPACING = floatPreferencesKey("book_word_spacing")
    val BOOK_FONT_FILE = stringPreferencesKey("book_font_file")
    val BOOK_JUSTIFY = booleanPreferencesKey("book_justify")
    val VERTICAL_TEXT = stringPreferencesKey("vertical_text")
    val VERTICAL_ENGLISH = stringPreferencesKey("vertical_english")
    val BOOK_THEME = stringPreferencesKey("book_theme")
    val BOOK_CUSTOM_BACKGROUND = intPreferencesKey("book_custom_background")
    val BOOK_CUSTOM_TEXT = intPreferencesKey("book_custom_text")
    val BOOK_CUSTOM_LINK = intPreferencesKey("book_custom_link")
    val TABLETOP_MODE = booleanPreferencesKey("tabletop_mode")
    val TTS_SPEED = floatPreferencesKey("tts_speed")
    val TTS_FOLLOW = booleanPreferencesKey("tts_follow")
    val TTS_AUTO_NEXT = booleanPreferencesKey("tts_auto_next")
    val TTS_LANGUAGE = stringPreferencesKey("tts_language")
    val HOME_STATS = booleanPreferencesKey("home_stats")
    val INCOGNITO = booleanPreferencesKey("incognito")

    val DOWNLOAD_WIFI_ONLY = booleanPreferencesKey("download_wifi_only")

    val LAST_SERVER = stringPreferencesKey("last_server")
}

private inline fun <reified E : Enum<E>> Preferences.enumOf(key: Preferences.Key<String>, default: E): E =
    this[key]?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default

internal fun Preferences.toAppSettings(): AppSettings {
    val defaults = AppSettings()
    // old installs only had a "dynamic color" switch
    val legacyAccent = if (this[PrefKeys.DYNAMIC_LEGACY] == false) Accent.Clover else Accent.Wallpaper
    // margins used to be three named steps
    val legacyMargin = when (this[PrefKeys.BOOK_MARGINS]) {
        "Narrow" -> 16
        "Wide" -> 48
        else -> defaults.bookMarginDp
    }
    val legacyInfoBar = InfoBar(
        title = this[PrefKeys.LEGACY_FOOTER_TITLE] ?: false,
        progress = this[PrefKeys.LEGACY_FOOTER_PROGRESS] ?: false,
        battery = this[PrefKeys.LEGACY_FOOTER_BATTERY] ?: false,
        clock = this[PrefKeys.LEGACY_FOOTER_CLOCK] ?: false,
    ).toMask()
    return AppSettings(
        themeMode = enumOf(PrefKeys.THEME, defaults.themeMode),
        accent = enumOf(PrefKeys.ACCENT, legacyAccent),
        amoled = this[PrefKeys.AMOLED] ?: defaults.amoled,
        accentHue = (this[PrefKeys.ACCENT_HUE] ?: defaults.accentHue).coerceIn(0f, 360f),
        contrast = enumOf(PrefKeys.CONTRAST, defaults.contrast),
        cornerStyle = enumOf(PrefKeys.CORNER_STYLE, defaults.cornerStyle),
        appFont = enumOf(PrefKeys.APP_FONT, defaults.appFont),
        textScale = enumOf(PrefKeys.TEXT_SCALE, defaults.textScale),
        navLabels = enumOf(PrefKeys.NAV_LABELS, defaults.navLabels),
        gridSpacing = enumOf(PrefKeys.GRID_SPACING, defaults.gridSpacing),
        showSubtitles = this[PrefKeys.SHOW_SUBTITLES] ?: defaults.showSubtitles,
        coverSize = enumOf(PrefKeys.COVER_SIZE, defaults.coverSize),
        showProgress = this[PrefKeys.SHOW_PROGRESS] ?: defaults.showProgress,
        motionStyle = enumOf(PrefKeys.MOTION, defaults.motionStyle),
        haptics = this[PrefKeys.HAPTICS] ?: defaults.haptics,
        holdToPeek = this[PrefKeys.HOLD_TO_PEEK] ?: defaults.holdToPeek,
        startTab = enumOf(PrefKeys.START_TAB, defaults.startTab),
        coverFlight = this[PrefKeys.COVER_FLIGHT] ?: defaults.coverFlight,
        peekBlur = this[PrefKeys.PEEK_BLUR] ?: defaults.peekBlur,
        downloadBadges = this[PrefKeys.DOWNLOAD_BADGES] ?: defaults.downloadBadges,
        homeContinue = this[PrefKeys.HOME_CONTINUE] ?: defaults.homeContinue,
        homeUpdated = this[PrefKeys.HOME_UPDATED] ?: defaults.homeUpdated,
        homeAdded = this[PrefKeys.HOME_ADDED] ?: defaults.homeAdded,
        librarySort = enumOf(PrefKeys.LIBRARY_SORT, defaults.librarySort),

        readingDirection = enumOf(PrefKeys.DIRECTION, defaults.readingDirection),
        readingStyle = enumOf(PrefKeys.READING_STYLE, defaults.readingStyle),
        autoDirection = this[PrefKeys.AUTO_DIRECTION] ?: defaults.autoDirection,
        imageTrim = this[PrefKeys.IMAGE_TRIM] ?: defaults.imageTrim,
        imageAutoContrast = this[PrefKeys.IMAGE_AUTO_CONTRAST] ?: defaults.imageAutoContrast,
        pageMode = enumOf(PrefKeys.PAGE_MODE, defaults.pageMode),
        readerBackground = enumOf(PrefKeys.READER_BACKGROUND, defaults.readerBackground),
        coverAlone = this[PrefKeys.COVER_ALONE] ?: defaults.coverAlone,
        tapZones = this[PrefKeys.TAP_ZONES] ?: defaults.tapZones,
        tapZoneSize = enumOf(PrefKeys.TAP_ZONE_SIZE, defaults.tapZoneSize),
        invertTapZones = this[PrefKeys.INVERT_TAP_ZONES] ?: defaults.invertTapZones,
        guidedView = this[PrefKeys.GUIDED_VIEW] ?: defaults.guidedView,
        outlinePanels = this[PrefKeys.OUTLINE_PANELS] ?: defaults.outlinePanels,
        pageTurn = enumOf(PrefKeys.PAGE_TURN, defaults.pageTurn),
        showPageNumber = this[PrefKeys.SHOW_PAGE_NUMBER] ?: defaults.showPageNumber,
        keepScreenOn = this[PrefKeys.KEEP_SCREEN_ON] ?: defaults.keepScreenOn,
        immersive = this[PrefKeys.IMMERSIVE] ?: defaults.immersive,
        volumeKeys = this[PrefKeys.VOLUME_KEYS] ?: defaults.volumeKeys,
        keepZoom = this[PrefKeys.KEEP_ZOOM] ?: defaults.keepZoom,
        readerBrightness = (this[PrefKeys.READER_BRIGHTNESS] ?: defaults.readerBrightness).coerceIn(0f, 1f),
        readerWarmth = (this[PrefKeys.READER_WARMTH] ?: defaults.readerWarmth).coerceIn(0f, 1f),
        readerOrientation = enumOf(PrefKeys.READER_ORIENTATION, defaults.readerOrientation),
        preloadScreens = (this[PrefKeys.PRELOAD_SCREENS] ?: defaults.preloadScreens).coerceIn(1, 4),
        doubleTapZoom = enumOf(PrefKeys.DOUBLE_TAP_ZOOM, defaults.doubleTapZoom),

        bookFontScale = (this[PrefKeys.FONT_SCALE] ?: defaults.bookFontScale).coerceIn(BOOK_SCALE_RANGE),
        bookFont = enumOf(PrefKeys.BOOK_FONT, defaults.bookFont),
        bookLineSpacing = (this[PrefKeys.BOOK_LINE_SPACING] ?: defaults.bookLineSpacing).coerceIn(BOOK_LINE_RANGE),
        bookMarginDp = (this[PrefKeys.BOOK_MARGIN_DP] ?: legacyMargin).coerceIn(BOOK_MARGIN_RANGE),
        bookTopPadDp = (this[PrefKeys.BOOK_TOP_PAD] ?: defaults.bookTopPadDp).coerceIn(BOOK_PAD_RANGE),
        bookBottomPadDp = (this[PrefKeys.BOOK_BOTTOM_PAD] ?: defaults.bookBottomPadDp).coerceIn(BOOK_PAD_RANGE),
        bookWeight = enumOf(PrefKeys.BOOK_WEIGHT, defaults.bookWeight),
        bookLetterSpacing = (this[PrefKeys.BOOK_LETTER_SPACING] ?: defaults.bookLetterSpacing).coerceIn(BOOK_LETTER_SPACING_RANGE),
        bookWordSpacing = (this[PrefKeys.BOOK_WORD_SPACING] ?: defaults.bookWordSpacing).coerceIn(BOOK_WORD_SPACING_RANGE),
        bookFontFile = this[PrefKeys.BOOK_FONT_FILE].orEmpty(),
        bookJustify = this[PrefKeys.BOOK_JUSTIFY] ?: defaults.bookJustify,
        verticalText = enumOf(PrefKeys.VERTICAL_TEXT, defaults.verticalText),
        verticalEnglish = enumOf(PrefKeys.VERTICAL_ENGLISH, defaults.verticalEnglish),
        bookTheme = enumOf(PrefKeys.BOOK_THEME, defaults.bookTheme),
        bookCustomBackground = this[PrefKeys.BOOK_CUSTOM_BACKGROUND] ?: defaults.bookCustomBackground,
        bookCustomText = this[PrefKeys.BOOK_CUSTOM_TEXT] ?: defaults.bookCustomText,
        bookCustomLink = this[PrefKeys.BOOK_CUSTOM_LINK] ?: defaults.bookCustomLink,
        tabletopMode = this[PrefKeys.TABLETOP_MODE] ?: defaults.tabletopMode,
        ttsSpeed = (this[PrefKeys.TTS_SPEED] ?: defaults.ttsSpeed).coerceIn(0.6f, 2f),
        ttsFollow = this[PrefKeys.TTS_FOLLOW] ?: defaults.ttsFollow,
        ttsAutoNext = this[PrefKeys.TTS_AUTO_NEXT] ?: defaults.ttsAutoNext,
        ttsLanguage = this[PrefKeys.TTS_LANGUAGE].orEmpty(),
        homeStats = this[PrefKeys.HOME_STATS] ?: defaults.homeStats,
        incognito = this[PrefKeys.INCOGNITO] ?: defaults.incognito,
        bookParagraphs = enumOf(PrefKeys.BOOK_PARAGRAPHS, defaults.bookParagraphs),
        bookIndent = this[PrefKeys.BOOK_INDENT] ?: defaults.bookIndent,
        bookHyphenate = this[PrefKeys.BOOK_HYPHENATE] ?: defaults.bookHyphenate,
        bookStyles = this[PrefKeys.BOOK_STYLES] ?: defaults.bookStyles,
        infoBook = InfoBar.of(this[PrefKeys.INFO_BAR_BOOK] ?: legacyInfoBar),
        infoPdf = InfoBar.of(this[PrefKeys.INFO_BAR_PDF] ?: legacyInfoBar),
        infoPages = InfoBar.of(this[PrefKeys.INFO_BAR_PAGES] ?: legacyInfoBar),
        infoWebtoon = InfoBar.of(this[PrefKeys.INFO_BAR_WEBTOON] ?: legacyInfoBar),
        seasonalEvents = this[PrefKeys.SEASONAL_EVENTS] ?: defaults.seasonalEvents,
        // a build for a store that does the updating has no announcement at all
        updateCheck = BuildConfig.UPDATE_CHECK && (this[PrefKeys.UPDATE_CHECK] ?: defaults.updateCheck),

        downloadWifiOnly = this[PrefKeys.DOWNLOAD_WIFI_ONLY] ?: defaults.downloadWifiOnly,
        downloadParallel = (this[PrefKeys.DOWNLOAD_PARALLEL] ?: defaults.downloadParallel).coerceIn(1, 3),
        autoDeleteRead = this[PrefKeys.AUTO_DELETE_READ] ?: defaults.autoDeleteRead,
        smartDownloads = this[PrefKeys.SMART_DOWNLOADS] ?: defaults.smartDownloads,
        chapterLookup = BuildConfig.CHAPTER_LOOKUP && (this[PrefKeys.CHAPTER_LOOKUP] ?: defaults.chapterLookup),
        mangaDexCovers = if (BuildConfig.CHAPTER_LOOKUP) enumOf(PrefKeys.MANGADEX_COVERS, defaults.mangaDexCovers) else MangaDexCovers.Off,
        smartAhead = (this[PrefKeys.SMART_AHEAD] ?: defaults.smartAhead).coerceIn(1, 5),
        smartCleanup = this[PrefKeys.SMART_CLEANUP] ?: defaults.smartCleanup,
        queueMarks = this[PrefKeys.QUEUE_MARKS] ?: defaults.queueMarks,
        notifyNewChapters = this[PrefKeys.NOTIFY_NEW_CHAPTERS] ?: defaults.notifyNewChapters,
        notifyDownloads = this[PrefKeys.NOTIFY_DOWNLOADS] ?: defaults.notifyDownloads,
        textCoverPlaceholder = this[PrefKeys.TEXT_COVER_PLACEHOLDER] ?: defaults.textCoverPlaceholder,
        mangaPageCovers = this[PrefKeys.MANGA_PAGE_COVERS] ?: defaults.mangaPageCovers,
        dataSaver = this[PrefKeys.DATA_SAVER] ?: defaults.dataSaver,
        garden = this[PrefKeys.GARDEN] ?: defaults.garden,
        weeklyGoalMinutes = (this[PrefKeys.WEEKLY_GOAL] ?: defaults.weeklyGoalMinutes).coerceIn(0, 3000),
        autoScrollSpeed = (this[PrefKeys.AUTO_SCROLL_SPEED] ?: defaults.autoScrollSpeed).coerceIn(1, 3),
    )
}

// settings are per profile; a new profile starts as a copy of the last used one
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsStore(
    private val context: Context,
    private val accounts: AccountStorage,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val opened = ConcurrentHashMap<String, DataStore<Preferences>>()
    private val lock = Mutex()
    private val folder: File get() = File(context.filesDir, "datastore")

    private fun fileFor(key: String) = File(folder, "$PREFIX$key$SUFFIX")

    private companion object {
        const val PREFIX = "profile_settings_"
        const val SUFFIX = ".preferences_pb"
        val DEVICE_LEVEL = setOf(PrefKeys.LAST_SERVER.name, PrefKeys.INCOGNITO.name)
    }

    private suspend fun storeFor(key: String): DataStore<Preferences> = lock.withLock { openLocked(key) }

    private suspend fun openLocked(key: String): DataStore<Preferences> {
        opened[key]?.let { return it }
        val file = fileFor(key)
        val seed: Preferences? = if (!file.isFile) {
            val latestKey = folder.listFiles { f -> f.name.startsWith(PREFIX) && f.name.endsWith(SUFFIX) }
                ?.maxByOrNull { it.lastModified() }?.name?.removePrefix(PREFIX)?.removeSuffix(SUFFIX)
            // must be the same store object the rest of the app uses
            if (latestKey != null && latestKey != key) openLocked(latestKey).data.first() else context.settingsStore.data.first()
        } else null
        val store = PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            scope = scope,
            produceFile = { file },
        )
        if (seed != null) {
            store.edit { prefs ->
                for ((k, v) in seed.asMap()) {
                    // device-level data isn't copied
                    if (k.name == PrefKeys.LAST_SERVER.name) continue
                    @Suppress("UNCHECKED_CAST")
                    prefs[k as Preferences.Key<Any>] = v
                }
            }
        }
        opened[key] = store
        return store
    }

    private val current: Flow<DataStore<Preferences>> = accounts.key.flatMapLatest { key ->
        if (key == null) flowOf(context.settingsStore) else flow { emit(storeFor(key)) }
    }

    private suspend fun currentStore(): DataStore<Preferences> = accounts.key.value?.let { storeFor(it) } ?: context.settingsStore

    val settings: Flow<AppSettings> = current.flatMapLatest { it.data }.map { it.toAppSettings() }

    val lastServer: Flow<String> = context.settingsStore.data.map { it[PrefKeys.LAST_SERVER].orEmpty() }

    suspend fun setLastServer(url: String) {
        context.settingsStore.edit { it[PrefKeys.LAST_SERVER] = url }
    }

    suspend fun <T> set(key: Preferences.Key<T>, value: T) {
        currentStore().edit { it[key] = value }
    }

    suspend fun <E : Enum<E>> setEnum(key: Preferences.Key<String>, value: E) = set(key, value.name)

    suspend fun exportPrefs(): Map<String, PrefEntry> = currentStore().data.first().asMap().toEntries(DEVICE_LEVEL)

    // replaces the settings with the ones from a backup, keeping the remembered server and incognito as they are here
    suspend fun importPrefs(entries: Map<String, PrefEntry>): Int {
        var taken = 0
        currentStore().edit { prefs ->
            val incognito = prefs[PrefKeys.INCOGNITO]
            prefs.clear()
            taken = prefs.putEntries(entries, DEVICE_LEVEL)
            if (incognito != null) prefs[PrefKeys.INCOGNITO] = incognito
        }
        return taken
    }

    suspend fun resetAll() {
        currentStore().edit { prefs ->
            val incognito = prefs[PrefKeys.INCOGNITO]
            prefs.clear()
            if (incognito != null) prefs[PrefKeys.INCOGNITO] = incognito
        }
    }

    suspend fun setReadingDirection(direction: ReadingDirection) = setEnum(PrefKeys.DIRECTION, direction)

    suspend fun setPageMode(mode: PageMode) = setEnum(PrefKeys.PAGE_MODE, mode)

    suspend fun setBookFontScale(scale: Float) = set(PrefKeys.FONT_SCALE, scale.coerceIn(BOOK_SCALE_RANGE))
}

fun AppSettings.infoBar(kind: InfoBarKind): InfoBar = when (kind) {
    InfoBarKind.Book -> infoBook
    InfoBarKind.Pdf -> infoPdf
    InfoBarKind.Pages -> infoPages
    InfoBarKind.Webtoon -> infoWebtoon
}

fun infoBarKey(kind: InfoBarKind): Preferences.Key<Int> = when (kind) {
    InfoBarKind.Book -> PrefKeys.INFO_BAR_BOOK
    InfoBarKind.Pdf -> PrefKeys.INFO_BAR_PDF
    InfoBarKind.Pages -> PrefKeys.INFO_BAR_PAGES
    InfoBarKind.Webtoon -> PrefKeys.INFO_BAR_WEBTOON
}
