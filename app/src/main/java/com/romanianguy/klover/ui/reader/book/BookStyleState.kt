package com.romanianguy.klover.ui.reader.book

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import com.romanianguy.klover.data.prefs.AppSettings
import com.romanianguy.klover.ui.reader.ReaderLayout
import kotlin.math.max
import kotlin.math.roundToInt

private const val BASE_FONT_DP = 19

// the look of the page: the reader's settings, the theme and the room the system bars and the hinge leave
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun rememberBookStyle(prefs: AppSettings, layout: ReaderLayout): BookStyle {
    val density = LocalDensity.current
    val palette = prefs.bookTheme.palette()
    val bars = WindowInsets.systemBarsIgnoringVisibility.asPaddingValues()
    val hingeDp = layout.hinge?.let { with(density) { it.width.toDp().value.toInt() } } ?: 0
    val margin = prefs.bookMargins.sidePadDp
    return remember(
        layout,
        prefs.bookFontScale,
        prefs.bookFont,
        prefs.bookLineSpacing,
        margin,
        prefs.bookJustify,
        prefs.tapZoneSize,
        prefs.bookParagraphs,
        prefs.bookIndent,
        prefs.bookHyphenate,
        prefs.bookStyles,
        palette,
        bars,
    ) {
        BookStyle(
            columns = if (layout.dual) 2 else 1,
            // keep text clear of the hinge
            sidePadDp = max(margin, hingeDp / 2 + margin / 2),
            topPadDp = bars.calculateTopPadding().value.toInt() + 20,
            bottomPadDp = bars.calculateBottomPadding().value.toInt() + 28,
            fontSizeDp = (BASE_FONT_DP * prefs.bookFontScale).roundToInt(),
            background = palette.background,
            text = palette.text,
            link = palette.link,
            selection = palette.selection,
            fontFamily = prefs.bookFont.composeFamily(),
            lineHeight = prefs.bookLineSpacing,
            justify = prefs.bookJustify,
            tapEdge = prefs.tapZoneSize.edge,
            paragraphGap = prefs.bookParagraphs.em,
            indent = prefs.bookIndent,
            hyphenate = prefs.bookHyphenate,
            bookStyles = prefs.bookStyles,
        )
    }
}
