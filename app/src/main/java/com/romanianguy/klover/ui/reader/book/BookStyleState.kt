package com.romanianguy.klover.ui.reader.book

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import com.romanianguy.klover.data.prefs.AppSettings
import com.romanianguy.klover.ui.common.LocalAppSettings
import com.romanianguy.klover.ui.common.reducedMotion
import com.romanianguy.klover.ui.reader.ReaderLayout
import kotlin.math.max
import kotlin.math.roundToInt

private const val BASE_FONT_DP = 19

private const val PAGE_COLOR_MS = 320

// room the footer line needs under the text
private const val FOOTER_MIN_PAD_DP = 34

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun rememberBookStyle(prefs: AppSettings, layout: ReaderLayout): BookStyle {
    val density = LocalDensity.current
    val palette = prefs.bookPalette()
    val family = rememberBookFamily(prefs)
    val bars = WindowInsets.systemBarsIgnoringVisibility.asPaddingValues()
    val hingeDp = layout.hinge?.let { with(density) { it.width.toDp().value.toInt() } } ?: 0
    val margin = prefs.bookMarginDp
    val footer = prefs.infoBook.any
    return remember(
        layout,
        prefs.bookFontScale,
        family,
        prefs.bookWeight,
        prefs.bookLetterSpacing,
        prefs.bookWordSpacing,
        prefs.bookTopPadDp,
        prefs.bookBottomPadDp,
        prefs.verticalText,
        prefs.verticalEnglish,
        footer,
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
            sidePadDp = max(margin, hingeDp / 2 + margin / 2),
            topPadDp = bars.calculateTopPadding().value.toInt() + prefs.bookTopPadDp,
            bottomPadDp = bars.calculateBottomPadding().value.toInt() + max(prefs.bookBottomPadDp, if (footer) FOOTER_MIN_PAD_DP else 0),
            fontSizeDp = (BASE_FONT_DP * prefs.bookFontScale).roundToInt(),
            background = palette.background,
            text = palette.text,
            link = palette.link,
            selection = palette.selection,
            word = palette.word,
            fontFamily = family,
            fontWeight = prefs.bookWeight.value,
            letterSpacing = prefs.bookLetterSpacing,
            wordSpacing = prefs.bookWordSpacing,
            lineHeight = prefs.bookLineSpacing,
            justify = prefs.bookJustify,
            tapEdge = prefs.tapZoneSize.edge,
            paragraphGap = prefs.bookParagraphs.em,
            indent = prefs.bookIndent,
            hyphenate = prefs.bookHyphenate,
            bookStyles = prefs.bookStyles,
            vertical = prefs.verticalText,
            verticalEnglish = prefs.verticalEnglish,
        )
    }
}

// a colour that eases to its new value when the page colour is changed, and just jumps with reduced motion
@Composable
internal fun animatedPageColor(target: Color): State<Color> {
    val reduced = LocalAppSettings.current.reducedMotion()
    return animateColorAsState(target, if (reduced) snap() else tween(PAGE_COLOR_MS), label = "page-colour")
}
