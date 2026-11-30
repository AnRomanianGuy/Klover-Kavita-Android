package com.romanianguy.klover.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.romanianguy.klover.data.model.LibraryKind
import com.romanianguy.klover.data.session.AccountStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Context.seriesReaderStore by preferencesDataStore(name = "series_reader",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() })

data class SeriesReaderPrefs(
    val direction: ReadingDirection? = null,
    val pageMode: PageMode? = null,
    val style: ReadingStyle? = null,
    val zoom: DoubleTapZoom? = null,
    val trim: Boolean? = null,
    val autoContrast: Boolean? = null,
    // percent, 0 is the page as it is
    val contrast: Int? = null,
    val brightness: Int? = null,
    // the book look this series has of its own: pref name to value, see bookLookKeys
    val book: Map<String, String> = emptyMap(),
) {
    val isEmpty: Boolean
        get() = direction == null && pageMode == null && style == null && zoom == null &&
            trim == null && autoContrast == null && contrast == null && brightness == null && book.isEmpty()

    // the touch-up is only the image settings, so they can be reset without touching the rest
    fun withoutImage() = copy(trim = null, autoContrast = null, contrast = null, brightness = null)

    fun withoutBook() = copy(book = emptyMap())

    fun encode(): String = (
        listOf(direction, pageMode, style, zoom).map { it?.name ?: "-" } +
            listOf(trim, autoContrast).map { if (it == null) "-" else if (it) "1" else "0" } +
            listOf(contrast, brightness).map { it?.toString() ?: "-" } +
            listOfNotNull(book.takeIf { it.isNotEmpty() }?.entries?.joinToString(";") { "${it.key}=${it.value}" })
        ).joinToString(",")

    companion object {
        // older saves have the first four parts only, the rest then read as not set
        fun decode(raw: String?): SeriesReaderPrefs {
            val parts = raw?.split(",").orEmpty()
            fun <E : Enum<E>> pick(index: Int, values: Array<E>): E? =
                parts.getOrNull(index)?.let { name -> values.firstOrNull { it.name == name } }
            fun flag(index: Int): Boolean? = when (parts.getOrNull(index)) {
                "1" -> true
                "0" -> false
                else -> null
            }
            return SeriesReaderPrefs(
                direction = pick(0, ReadingDirection.entries.toTypedArray()),
                pageMode = pick(1, PageMode.entries.toTypedArray()),
                style = pick(2, ReadingStyle.entries.toTypedArray()),
                zoom = pick(3, DoubleTapZoom.entries.toTypedArray()),
                trim = flag(4),
                autoContrast = flag(5),
                contrast = parts.getOrNull(6)?.toIntOrNull()?.coerceIn(-CONTRAST_RANGE, CONTRAST_RANGE),
                brightness = parts.getOrNull(7)?.toIntOrNull()?.coerceIn(-BRIGHTNESS_RANGE, BRIGHTNESS_RANGE),
                book = parts.getOrNull(8).orEmpty().split(";").mapNotNull { pair ->
                    pair.split("=", limit = 2).takeIf { it.size == 2 && it[0] in bookLookKeys }?.let { it[0] to it[1] }
                }.toMap(),
            )
        }
    }
}

// the settings a series can look different in: what the text looks like, not how it behaves
val bookLookKeys: Set<String> = setOf(
    PrefKeys.FONT_SCALE.name, PrefKeys.BOOK_LINE_SPACING.name, PrefKeys.BOOK_LETTER_SPACING.name,
    PrefKeys.BOOK_WORD_SPACING.name, PrefKeys.BOOK_MARGIN_DP.name, PrefKeys.BOOK_TOP_PAD.name, PrefKeys.BOOK_BOTTOM_PAD.name,
    PrefKeys.BOOK_FONT.name, PrefKeys.BOOK_FONT_FILE.name, PrefKeys.BOOK_WEIGHT.name, PrefKeys.BOOK_THEME.name,
    PrefKeys.BOOK_CUSTOM_BACKGROUND.name, PrefKeys.BOOK_CUSTOM_TEXT.name, PrefKeys.BOOK_CUSTOM_LINK.name,
)

// the book look as it is now, to start a series' own from
fun bookLookOf(s: AppSettings): Map<String, String> = mapOf(
    PrefKeys.FONT_SCALE.name to s.bookFontScale.toString(),
    PrefKeys.BOOK_LINE_SPACING.name to s.bookLineSpacing.toString(),
    PrefKeys.BOOK_LETTER_SPACING.name to s.bookLetterSpacing.toString(),
    PrefKeys.BOOK_WORD_SPACING.name to s.bookWordSpacing.toString(),
    PrefKeys.BOOK_MARGIN_DP.name to s.bookMarginDp.toString(),
    PrefKeys.BOOK_TOP_PAD.name to s.bookTopPadDp.toString(),
    PrefKeys.BOOK_BOTTOM_PAD.name to s.bookBottomPadDp.toString(),
    PrefKeys.BOOK_FONT.name to s.bookFont.name,
    PrefKeys.BOOK_FONT_FILE.name to s.bookFontFile,
    PrefKeys.BOOK_WEIGHT.name to s.bookWeight.name,
    PrefKeys.BOOK_THEME.name to s.bookTheme.name,
    PrefKeys.BOOK_CUSTOM_BACKGROUND.name to s.bookCustomBackground.toString(),
    PrefKeys.BOOK_CUSTOM_TEXT.name to s.bookCustomText.toString(),
    PrefKeys.BOOK_CUSTOM_LINK.name to s.bookCustomLink.toString(),
)

// what a series says about its book look wins over the general settings; anything it lacks or that does not parse stays general
fun AppSettings.withBookLook(look: Map<String, String>): AppSettings {
    if (look.isEmpty()) return this
    fun float(key: Preferences.Key<Float>, range: ClosedFloatingPointRange<Float>) =
        look[key.name]?.toFloatOrNull()?.coerceIn(range)
    fun int(key: Preferences.Key<Int>, range: IntRange) = look[key.name]?.toIntOrNull()?.coerceIn(range)
    fun color(key: Preferences.Key<Int>) = look[key.name]?.toIntOrNull()
    return copy(
        bookFontScale = float(PrefKeys.FONT_SCALE, BOOK_SCALE_RANGE) ?: bookFontScale,
        bookLineSpacing = float(PrefKeys.BOOK_LINE_SPACING, BOOK_LINE_RANGE) ?: bookLineSpacing,
        bookLetterSpacing = float(PrefKeys.BOOK_LETTER_SPACING, BOOK_LETTER_SPACING_RANGE) ?: bookLetterSpacing,
        bookWordSpacing = float(PrefKeys.BOOK_WORD_SPACING, BOOK_WORD_SPACING_RANGE) ?: bookWordSpacing,
        bookMarginDp = int(PrefKeys.BOOK_MARGIN_DP, BOOK_MARGIN_RANGE) ?: bookMarginDp,
        bookTopPadDp = int(PrefKeys.BOOK_TOP_PAD, BOOK_PAD_RANGE) ?: bookTopPadDp,
        bookBottomPadDp = int(PrefKeys.BOOK_BOTTOM_PAD, BOOK_PAD_RANGE) ?: bookBottomPadDp,
        bookFont = BookFont.entries.firstOrNull { it.name == look[PrefKeys.BOOK_FONT.name] } ?: bookFont,
        bookFontFile = look[PrefKeys.BOOK_FONT_FILE.name] ?: bookFontFile,
        bookWeight = BookWeight.entries.firstOrNull { it.name == look[PrefKeys.BOOK_WEIGHT.name] } ?: bookWeight,
        bookTheme = BookTheme.entries.firstOrNull { it.name == look[PrefKeys.BOOK_THEME.name] } ?: bookTheme,
        bookCustomBackground = color(PrefKeys.BOOK_CUSTOM_BACKGROUND) ?: bookCustomBackground,
        bookCustomText = color(PrefKeys.BOOK_CUSTOM_TEXT) ?: bookCustomText,
        bookCustomLink = color(PrefKeys.BOOK_CUSTOM_LINK) ?: bookCustomLink,
    )
}

const val CONTRAST_RANGE = 50
const val BRIGHTNESS_RANGE = 30

fun defaultDirectionFor(libraryType: Int?): ReadingDirection? = when (libraryType?.let(LibraryKind::from)) {
    LibraryKind.Manga -> ReadingDirection.RightToLeft
    LibraryKind.Comic, LibraryKind.ComicVine -> ReadingDirection.LeftToRight
    else -> null
}

// a choice for the series wins, then what the series looks like (its tags, language and page shapes) and the library's
// default (manga right to left, comics left to right) when detection is on, then the general setting. Detection can turn
// a series into a webtoon but never turns a general webtoon choice back into pages
fun effectiveReaderSettings(
    global: AppSettings,
    series: SeriesReaderPrefs,
    libraryType: Int?,
    guess: ContentGuess? = null,
): AppSettings = global.copy(
    readingDirection = series.direction
        ?: (if (global.autoDirection) guess?.direction ?: defaultDirectionFor(libraryType) else null)
        ?: global.readingDirection,
    pageMode = series.pageMode ?: global.pageMode,
    readingStyle = series.style
        ?: (if (global.autoDirection && guess?.style == ReadingStyle.Webtoon) ReadingStyle.Webtoon else global.readingStyle),
    doubleTapZoom = series.zoom ?: global.doubleTapZoom,
    imageTrim = series.trim ?: global.imageTrim,
    imageAutoContrast = series.autoContrast ?: global.imageAutoContrast,
    imageContrast = series.contrast ?: 0,
    imageBrightness = series.brightness ?: 0,
).withBookLook(series.book)

internal fun seriesKey(account: String, seriesId: Int) = stringPreferencesKey("series_${account}_$seriesId")

private val LEGACY_KEY = Regex("series_(\\d+)")

// per series and per account, on the device only; data from before accounts goes to the first account signed in
class SeriesReaderStore(
    private val store: DataStore<Preferences>,
    private val accounts: AccountStorage,
    scope: CoroutineScope,
) {
    init {
        scope.launch {
            val first = accounts.key.filterNotNull().first()
            adoptLegacy(first)
        }
    }

    private suspend fun adoptLegacy(account: String) {
        store.edit { stored ->
            for (entry in stored.asMap().entries.toList()) {
                val id = LEGACY_KEY.matchEntire(entry.key.name)?.groupValues?.get(1)?.toIntOrNull() ?: continue
                val target = seriesKey(account, id)
                if (stored[target] == null) stored[target] = entry.value as String
                stored.remove(stringPreferencesKey(entry.key.name))
            }
        }
    }

    fun prefs(seriesId: Int): Flow<SeriesReaderPrefs> =
        combine(store.data, accounts.key) { stored, account ->
            if (account == null) SeriesReaderPrefs() else SeriesReaderPrefs.decode(stored[seriesKey(account, seriesId)])
        }

    suspend fun update(seriesId: Int, change: (SeriesReaderPrefs) -> SeriesReaderPrefs) {
        val account = accounts.key.value ?: return // signed out: nobody to remember it for
        val key = seriesKey(account, seriesId)
        store.edit { stored ->
            val next = change(SeriesReaderPrefs.decode(stored[key]))
            if (next.isEmpty) stored.remove(key) else stored[key] = next.encode()
        }
    }

    suspend fun clear(seriesId: Int) = update(seriesId) { SeriesReaderPrefs() }

    suspend fun exportAll(): Map<String, String> {
        val account = accounts.key.value ?: return emptyMap()
        val prefix = "series_${account}_"
        return store.data.first().asMap().entries
            .filter { it.key.name.startsWith(prefix) && it.value is String }
            .associate { it.key.name.removePrefix(prefix) to it.value as String }
    }

    suspend fun importAll(entries: Map<String, String>): Int {
        val account = accounts.key.value ?: return 0
        val prefix = "series_${account}_"
        var taken = 0
        store.edit { stored ->
            stored.asMap().keys.filter { it.name.startsWith(prefix) }.forEach { stored.remove(it) }
            for ((id, value) in entries) {
                if (id.toIntOrNull() == null || value.isBlank()) continue
                stored[seriesKey(account, id.toInt())] = value
                taken++
            }
        }
        return taken
    }
}

fun SeriesReaderStore(context: Context, accounts: AccountStorage, scope: CoroutineScope) =
    SeriesReaderStore(context.seriesReaderStore, accounts, scope)
