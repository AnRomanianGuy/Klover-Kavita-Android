package com.romanianguy.klover.ui.settings

import androidx.compose.material.icons.filled.Wallpaper
import com.romanianguy.klover.R
import com.romanianguy.klover.data.prefs.Accent
import com.romanianguy.klover.data.prefs.AppFont
import com.romanianguy.klover.data.prefs.BookFont
import com.romanianguy.klover.data.prefs.BookWeight
import com.romanianguy.klover.data.prefs.ContrastLevel
import com.romanianguy.klover.data.prefs.CornerStyle
import com.romanianguy.klover.data.prefs.CoverSize
import com.romanianguy.klover.data.prefs.DoubleTapZoom
import com.romanianguy.klover.data.prefs.GridSpacing
import com.romanianguy.klover.data.prefs.MangaDexCovers
import com.romanianguy.klover.data.prefs.MotionStyle
import com.romanianguy.klover.data.prefs.NavLabels
import com.romanianguy.klover.data.prefs.PageTurn
import com.romanianguy.klover.data.prefs.ParagraphSpacing
import com.romanianguy.klover.data.prefs.ReaderBackground
import com.romanianguy.klover.data.prefs.ReaderOrientation
import com.romanianguy.klover.data.prefs.StartTab
import com.romanianguy.klover.data.prefs.TapZoneSize
import com.romanianguy.klover.data.prefs.TextScale
import com.romanianguy.klover.data.prefs.ThemeMode
import com.romanianguy.klover.data.repo.LibrarySort

internal fun LibrarySort.labelRes() = when (this) {
    LibrarySort.Name -> R.string.sort_name
    LibrarySort.RecentlyAdded -> R.string.sort_added
    LibrarySort.RecentlyUpdated -> R.string.sort_updated
    LibrarySort.ReleaseYear -> R.string.sort_year
}

internal fun TapZoneSize.labelRes() = when (this) {
    TapZoneSize.Narrow -> R.string.tap_size_narrow
    TapZoneSize.Normal -> R.string.tap_size_normal
    TapZoneSize.Wide -> R.string.tap_size_wide
}

internal fun ContrastLevel.labelRes() = when (this) {
    ContrastLevel.Standard -> R.string.contrast_standard
    ContrastLevel.Medium -> R.string.contrast_medium
    ContrastLevel.High -> R.string.contrast_high
}

internal fun CornerStyle.labelRes() = when (this) {
    CornerStyle.Sharp -> R.string.corners_sharp
    CornerStyle.Standard -> R.string.corners_standard
    CornerStyle.Round -> R.string.corners_round
}

internal fun AppFont.labelRes() = when (this) {
    AppFont.Default -> R.string.font_default
    AppFont.Serif -> R.string.font_serif
    AppFont.Mono -> R.string.font_mono
}

internal fun TextScale.labelRes() = when (this) {
    TextScale.Small -> R.string.text_small
    TextScale.Default -> R.string.text_default
    TextScale.Large -> R.string.text_large
    TextScale.Huge -> R.string.text_huge
}

internal fun NavLabels.labelRes() = when (this) {
    NavLabels.Selected -> R.string.nav_labels_selected
    NavLabels.Always -> R.string.nav_labels_always
    NavLabels.Never -> R.string.nav_labels_never
}

internal fun GridSpacing.labelRes() = when (this) {
    GridSpacing.Compact -> R.string.spacing_compact
    GridSpacing.Normal -> R.string.spacing_normal
    GridSpacing.Relaxed -> R.string.spacing_relaxed
}

internal fun MangaDexCovers.labelRes() = when (this) {
    MangaDexCovers.Off -> R.string.mangadex_covers_off
    MangaDexCovers.Pages -> R.string.mangadex_covers_pages
    MangaDexCovers.Always -> R.string.mangadex_covers_always
}

internal fun ReaderOrientation.labelRes() = when (this) {
    ReaderOrientation.Auto -> R.string.orientation_auto
    ReaderOrientation.Portrait -> R.string.orientation_portrait
    ReaderOrientation.Landscape -> R.string.orientation_landscape
}

internal fun DoubleTapZoom.labelRes() = when (this) {
    DoubleTapZoom.Gentle -> R.string.zoom_gentle
    DoubleTapZoom.Normal -> R.string.zoom_normal
    DoubleTapZoom.Close -> R.string.zoom_close
}

internal fun ParagraphSpacing.labelRes() = when (this) {
    ParagraphSpacing.Book -> R.string.paragraphs_book
    ParagraphSpacing.Tight -> R.string.paragraphs_tight
    ParagraphSpacing.Normal -> R.string.paragraphs_normal
    ParagraphSpacing.Wide -> R.string.paragraphs_wide
}

internal fun ThemeMode.labelRes() = when (this) {
    ThemeMode.System -> R.string.theme_system
    ThemeMode.Light -> R.string.theme_light
    ThemeMode.Dark -> R.string.theme_dark
}

internal fun Accent.labelRes() = when (this) {
    Accent.Wallpaper -> R.string.accent_wallpaper
    Accent.Custom -> R.string.accent_custom
    Accent.Clover -> R.string.accent_clover
    Accent.Ocean -> R.string.accent_ocean
    Accent.Violet -> R.string.accent_violet
    Accent.Rose -> R.string.accent_rose
    Accent.Amber -> R.string.accent_amber
    Accent.Teal -> R.string.accent_teal
    Accent.Graphite -> R.string.accent_graphite
}

internal fun CoverSize.labelRes() = when (this) {
    CoverSize.Small -> R.string.cover_small
    CoverSize.Medium -> R.string.cover_medium
    CoverSize.Large -> R.string.cover_large
}

internal fun StartTab.labelRes() = when (this) {
    StartTab.Home -> R.string.nav_home
    StartTab.Library -> R.string.nav_library
    StartTab.WantToRead -> R.string.nav_want_to_read
}

internal fun MotionStyle.labelRes() = when (this) {
    MotionStyle.Bouncy -> R.string.motion_bouncy
    MotionStyle.Calm -> R.string.motion_calm
    MotionStyle.Reduced -> R.string.motion_reduced
}

internal fun ReaderBackground.labelRes() = when (this) {
    ReaderBackground.Black -> R.string.reader_bg_black
    ReaderBackground.Dark -> R.string.reader_bg_dark
    ReaderBackground.Paper -> R.string.reader_bg_paper
    ReaderBackground.Theme -> R.string.reader_bg_theme
}

internal fun PageTurn.labelRes() = when (this) {
    PageTurn.Slide -> R.string.reader_turn_slide
    PageTurn.Fade -> R.string.reader_turn_fade
    PageTurn.Instant -> R.string.reader_turn_instant
    PageTurn.Flip -> R.string.reader_turn_flip
}

internal fun BookFont.labelRes() = when (this) {
    BookFont.Serif -> R.string.book_font_serif
    BookFont.Sans -> R.string.book_font_sans
    BookFont.Mono -> R.string.book_font_mono
    BookFont.Dyslexic -> R.string.book_font_dyslexic
}

internal fun BookWeight.labelRes() = when (this) {
    BookWeight.Light -> R.string.book_weight_light
    BookWeight.Regular -> R.string.book_weight_regular
    BookWeight.Medium -> R.string.book_weight_medium
    BookWeight.Bold -> R.string.book_weight_bold
}
