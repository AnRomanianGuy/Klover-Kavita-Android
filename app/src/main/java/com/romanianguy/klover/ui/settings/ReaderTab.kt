package com.romanianguy.klover.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.romanianguy.klover.BuildConfig
import com.romanianguy.klover.R
import com.romanianguy.klover.data.prefs.AppSettings
import com.romanianguy.klover.data.prefs.BOOK_LETTER_SPACING_RANGE
import com.romanianguy.klover.data.prefs.BOOK_WORD_SPACING_RANGE
import com.romanianguy.klover.data.prefs.BOOK_MARGIN_RANGE
import com.romanianguy.klover.data.prefs.BOOK_PAD_RANGE
import com.romanianguy.klover.data.prefs.BookWeight
import com.romanianguy.klover.data.prefs.DoubleTapZoom
import com.romanianguy.klover.data.prefs.InfoBarKind
import com.romanianguy.klover.data.prefs.MangaDexCovers
import com.romanianguy.klover.data.prefs.PageMode
import com.romanianguy.klover.data.prefs.PageTurn
import com.romanianguy.klover.data.prefs.ParagraphSpacing
import com.romanianguy.klover.data.prefs.PrefKeys
import com.romanianguy.klover.data.prefs.ReaderBackground
import com.romanianguy.klover.data.prefs.ReaderOrientation
import com.romanianguy.klover.data.prefs.ReadingDirection
import com.romanianguy.klover.data.prefs.ReadingStyle
import com.romanianguy.klover.data.prefs.TapZoneSize
import com.romanianguy.klover.ui.common.ConnectedChoiceGroup
import com.romanianguy.klover.ui.common.KloverSlider
import com.romanianguy.klover.ui.common.reveal
import com.romanianguy.klover.ui.reader.InfoBarChips
import com.romanianguy.klover.ui.reader.book.BookFontPicker
import com.romanianguy.klover.ui.reader.book.BookThemeSection
import com.romanianguy.klover.ui.reader.book.VoiceLanguagePicker
import com.romanianguy.klover.ui.reader.book.bookPalette
import com.romanianguy.klover.ui.reader.book.rememberBookFamily

@Composable
internal fun ReaderTab(settings: AppSettings, vm: SettingsViewModel) {
    PagesGroup(settings, vm)
    FoldablesGroup(settings, vm)
    BehaviorGroup(settings, vm)
    InfoBarGroup(settings, vm)
    ReadAloudGroup(settings, vm)
    BooksGroup(settings, vm)
    ExperimentalGroup(settings, vm)
}

@Composable
private fun PagesGroup(settings: AppSettings, vm: SettingsViewModel) {
    SettingsGroup(R.string.settings_reader_pages, Modifier.reveal(0)) {
        ChoiceSetting(R.string.reader_style) {
            ConnectedChoiceGroup(
                ReadingStyle.entries,
                settings.readingStyle,
                { vm.setEnum(PrefKeys.READING_STYLE, it) },
            ) {
                Text(
                    stringResource(
                        if (it == ReadingStyle.Pages) R.string.reader_style_pages else R.string.reader_style_webtoon,
                    ),
                )
            }
        }
        SwitchSetting(
            title = R.string.reader_auto_direction,
            hint = R.string.reader_auto_direction_hint,
            checked = settings.autoDirection,
            onChange = { vm.set(PrefKeys.AUTO_DIRECTION, it) },
        )
        SwitchSetting(
            title = R.string.settings_image_trim,
            hint = R.string.reader_image_trim_hint,
            checked = settings.imageTrim,
            onChange = { vm.set(PrefKeys.IMAGE_TRIM, it) },
        )
        SwitchSetting(
            title = R.string.settings_image_auto,
            hint = R.string.reader_image_auto_hint,
            checked = settings.imageAutoContrast,
            onChange = { vm.set(PrefKeys.IMAGE_AUTO_CONTRAST, it) },
        )
        ChoiceSetting(R.string.reader_direction) {
            ConnectedChoiceGroup(
                ReadingDirection.entries,
                settings.readingDirection,
                { vm.setEnum(PrefKeys.DIRECTION, it) },
            ) { Text(stringResource(if (it == ReadingDirection.LeftToRight) R.string.reader_ltr else R.string.reader_rtl)) }
        }
        ChoiceSetting(R.string.reader_page_mode) {
            ConnectedChoiceGroup(
                PageMode.entries,
                settings.pageMode,
                { vm.setEnum(PrefKeys.PAGE_MODE, it) },
            ) {
                Text(
                    stringResource(
                        when (it) {
                            PageMode.Auto -> R.string.reader_mode_auto
                            PageMode.Single -> R.string.reader_mode_single
                            PageMode.Double -> R.string.reader_mode_double
                        },
                    ),
                )
            }
        }
        SwitchSetting(
            title = R.string.reader_cover_alone,
            hint = R.string.reader_cover_alone_hint,
            checked = settings.coverAlone,
            onChange = { vm.set(PrefKeys.COVER_ALONE, it) },
        )
        ChoiceSetting(R.string.reader_background) {
            ConnectedChoiceGroup(
                ReaderBackground.entries,
                settings.readerBackground,
                { vm.setEnum(PrefKeys.READER_BACKGROUND, it) },
            ) {
                Text(stringResource(it.labelRes()), maxLines = 1)
            }
        }
        ChoiceSetting(R.string.reader_page_turn) {
            ConnectedChoiceGroup(PageTurn.entries, settings.pageTurn, { vm.setEnum(PrefKeys.PAGE_TURN, it) }) {
                Text(stringResource(it.labelRes()), maxLines = 1)
            }
        }
    }
}

@Composable
private fun FoldablesGroup(settings: AppSettings, vm: SettingsViewModel) {
    SettingsGroup(R.string.settings_foldables, Modifier.reveal(1)) {
        SwitchSetting(
            title = R.string.settings_tabletop,
            hint = R.string.settings_tabletop_hint,
            checked = settings.tabletopMode,
            onChange = { vm.set(PrefKeys.TABLETOP_MODE, it) },
        )
    }
}

@Composable
private fun InfoBarGroup(settings: AppSettings, vm: SettingsViewModel) {
    SettingsGroup(R.string.reader_footer, Modifier.reveal(2)) {
        Text(
            stringResource(R.string.reader_footer_hint),
            Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val kinds = listOf(
            InfoBarKind.Book to R.string.reader_footer_kind_book,
            InfoBarKind.Pdf to R.string.reader_footer_kind_pdf,
            InfoBarKind.Pages to R.string.reader_footer_kind_pages,
            InfoBarKind.Webtoon to R.string.reader_footer_kind_webtoon,
        )
        for ((kind, label) in kinds) {
            ChoiceSetting(label) { InfoBarChips(kind, settings, { key, value -> vm.set(key, value) }) }
        }
    }
}

@Composable
private fun BehaviorGroup(settings: AppSettings, vm: SettingsViewModel) {
    val systemLabel = stringResource(R.string.reader_brightness_system)
    SettingsGroup(R.string.settings_reader_behavior, Modifier.reveal(2)) {
        SwitchSetting(
            R.string.reader_tap_zones,
            checked = settings.tapZones,
            onChange = { vm.set(PrefKeys.TAP_ZONES, it) },
        )
        if (settings.tapZones) {
            ChoiceSetting(R.string.reader_tap_size) {
                ConnectedChoiceGroup(
                    TapZoneSize.entries,
                    settings.tapZoneSize,
                    { vm.setEnum(PrefKeys.TAP_ZONE_SIZE, it) },
                ) {
                    Text(stringResource(it.labelRes()), maxLines = 1)
                }
            }
        }
        SwitchSetting(
            title = R.string.reader_invert_tap,
            checked = settings.invertTapZones,
            enabled = settings.tapZones,
            onChange = { vm.set(PrefKeys.INVERT_TAP_ZONES, it) },
        )
        SwitchSetting(
            R.string.reader_volume_keys,
            checked = settings.volumeKeys,
            onChange = { vm.set(PrefKeys.VOLUME_KEYS, it) },
        )
        SwitchSetting(
            title = R.string.reader_keep_zoom,
            hint = R.string.reader_keep_zoom_hint,
            checked = settings.keepZoom,
            onChange = { vm.set(PrefKeys.KEEP_ZOOM, it) },
        )
        SwitchSetting(
            R.string.reader_show_page_number,
            checked = settings.showPageNumber,
            onChange = { vm.set(PrefKeys.SHOW_PAGE_NUMBER, it) },
        )
        SwitchSetting(
            R.string.reader_keep_awake,
            checked = settings.keepScreenOn,
            onChange = { vm.set(PrefKeys.KEEP_SCREEN_ON, it) },
        )
        if (BuildConfig.UPDATE_CHECK) SwitchSetting(
            title = R.string.settings_update_check,
            hint = R.string.settings_update_check_hint,
            checked = settings.updateCheck,
            onChange = { vm.set(PrefKeys.UPDATE_CHECK, it) },
        )
        if (BuildConfig.CHAPTER_LOOKUP) SwitchSetting(
            title = R.string.settings_chapter_lookup,
            hint = R.string.settings_chapter_lookup_hint,
            checked = settings.chapterLookup,
            onChange = { vm.set(PrefKeys.CHAPTER_LOOKUP, it) },
        )
        if (BuildConfig.CHAPTER_LOOKUP) ChoiceSetting(R.string.settings_mangadex_covers) {
            ConnectedChoiceGroup(
                MangaDexCovers.entries,
                settings.mangaDexCovers,
                { vm.setEnum(PrefKeys.MANGADEX_COVERS, it) },
            ) {
                Text(stringResource(it.labelRes()), maxLines = 1)
            }
            Text(
                stringResource(R.string.settings_mangadex_covers_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        SwitchSetting(
            R.string.reader_immersive,
            checked = settings.immersive,
            onChange = { vm.set(PrefKeys.IMMERSIVE, it) },
        )
        SliderSetting(
            R.string.reader_brightness, settings.readerBrightness, 0f..1f, PrefKeys.READER_BRIGHTNESS, vm,
        ) { if (it < 0.05f) systemLabel else "${(it * 100).toInt()}%" }
        SliderSetting(R.string.reader_warmth, settings.readerWarmth, 0f..1f, PrefKeys.READER_WARMTH, vm) { "${(it * 100).toInt()}%" }
        ChoiceSetting(R.string.reader_orientation) {
            ConnectedChoiceGroup(
                ReaderOrientation.entries,
                settings.readerOrientation,
                { vm.setEnum(PrefKeys.READER_ORIENTATION, it) },
            ) {
                Text(stringResource(it.labelRes()), maxLines = 1)
            }
        }
        ChoiceSetting(R.string.reader_preload) {
            ConnectedChoiceGroup(
                listOf(1, 2, 3, 4),
                settings.preloadScreens,
                { vm.set(PrefKeys.PRELOAD_SCREENS, it) },
            ) { Text("$it") }
        }
        ChoiceSetting(R.string.reader_double_tap) {
            ConnectedChoiceGroup(
                DoubleTapZoom.entries,
                settings.doubleTapZoom,
                { vm.setEnum(PrefKeys.DOUBLE_TAP_ZOOM, it) },
            ) {
                Text(stringResource(it.labelRes()), maxLines = 1)
            }
        }
    }
}

@Composable
private fun ReadAloudGroup(settings: AppSettings, vm: SettingsViewModel) {
    SettingsGroup(R.string.settings_read_aloud, Modifier.reveal(3)) {
        SliderSetting(
            R.string.settings_read_aloud_speed,
            settings.ttsSpeed,
            0.6f..2f,
            PrefKeys.TTS_SPEED,
            vm,
        ) { "%.2fx".format(it) }
        ChoiceSetting(R.string.read_aloud_language) {
            VoiceLanguagePicker(settings.ttsLanguage, onSelect = { vm.set(PrefKeys.TTS_LANGUAGE, it) })
        }
        SwitchSetting(
            title = R.string.settings_read_aloud_follow,
            hint = R.string.settings_read_aloud_follow_hint,
            checked = settings.ttsFollow,
            onChange = { vm.set(PrefKeys.TTS_FOLLOW, it) },
        )
        SwitchSetting(
            R.string.settings_read_aloud_next,
            checked = settings.ttsAutoNext,
            onChange = { vm.set(PrefKeys.TTS_AUTO_NEXT, it) },
        )
    }
}

@Composable
private fun BooksGroup(settings: AppSettings, vm: SettingsViewModel) {
    SettingsGroup(R.string.settings_reader_books, Modifier.reveal(4)) {
        BookPreview(settings)
        SliderSetting(
            R.string.book_text_size,
            settings.bookFontScale,
            0.7f..2.2f,
            PrefKeys.FONT_SCALE,
            vm,
        ) { "${(it * 100).toInt()}%" }
        SliderSetting(
            R.string.book_line_spacing,
            settings.bookLineSpacing,
            1.2f..2.2f,
            PrefKeys.BOOK_LINE_SPACING,
            vm,
        ) { "%.1f".format(it) }
        SliderSetting(
            R.string.book_letter_spacing,
            settings.bookLetterSpacing,
            BOOK_LETTER_SPACING_RANGE,
            PrefKeys.BOOK_LETTER_SPACING,
            vm,
        ) { "%.2f em".format(it) }
        SliderSetting(
            R.string.book_word_spacing,
            settings.bookWordSpacing,
            BOOK_WORD_SPACING_RANGE,
            PrefKeys.BOOK_WORD_SPACING,
            vm,
        ) { "%.2f em".format(it) }
        ChoiceSetting(R.string.book_font) {
            BookFontPicker(settings, onSet = { key, value -> vm.set(key, value) })
        }
        ChoiceSetting(R.string.book_weight) {
            ConnectedChoiceGroup(BookWeight.entries, settings.bookWeight, { vm.setEnum(PrefKeys.BOOK_WEIGHT, it) }) {
                Text(stringResource(it.labelRes()), maxLines = 1)
            }
        }
        IntSliderSetting(R.string.book_margins, settings.bookMarginDp, BOOK_MARGIN_RANGE, PrefKeys.BOOK_MARGIN_DP, vm)
        IntSliderSetting(R.string.book_margin_top, settings.bookTopPadDp, BOOK_PAD_RANGE, PrefKeys.BOOK_TOP_PAD, vm)
        IntSliderSetting(R.string.book_margin_bottom, settings.bookBottomPadDp, BOOK_PAD_RANGE, PrefKeys.BOOK_BOTTOM_PAD, vm)
        SwitchSetting(
            R.string.book_justify,
            checked = settings.bookJustify,
            onChange = { vm.set(PrefKeys.BOOK_JUSTIFY, it) },
        )
        SwitchSetting(
            R.string.book_hyphenate,
            checked = settings.bookHyphenate,
            onChange = { vm.set(PrefKeys.BOOK_HYPHENATE, it) },
        )
        SwitchSetting(
            R.string.book_styles,
            hint = R.string.book_styles_hint,
            checked = settings.bookStyles,
            onChange = { vm.set(PrefKeys.BOOK_STYLES, it) },
        )
        SwitchSetting(
            R.string.book_indent,
            checked = settings.bookIndent,
            onChange = { vm.set(PrefKeys.BOOK_INDENT, it) },
        )
        ChoiceSetting(R.string.book_paragraphs) {
            ConnectedChoiceGroup(
                ParagraphSpacing.entries,
                settings.bookParagraphs,
                { vm.setEnum(PrefKeys.BOOK_PARAGRAPHS, it) },
            ) {
                Text(stringResource(it.labelRes()), maxLines = 1)
            }
        }
        ChoiceSetting(R.string.reader_page_turn) {
            ConnectedChoiceGroup(PageTurn.entries, settings.pageTurn, { vm.setEnum(PrefKeys.PAGE_TURN, it) }) {
                Text(stringResource(it.labelRes()), maxLines = 1)
            }
        }
        ChoiceSetting(R.string.book_theme) {
            BookThemeSection(
                settings,
                onTheme = { vm.setEnum(PrefKeys.BOOK_THEME, it) },
                onColor = { key, argb -> vm.set(key, argb) },
            )
        }
    }
}

@Composable
internal fun HueSetting(hue: Float, onChange: (Float) -> Unit) {
    var draft by remember(hue) { mutableFloatStateOf(hue) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(stringResource(R.string.settings_accent_hue), style = MaterialTheme.typography.bodyLarge)
        Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f, 0.62f, 0.78f) })),
            )
            KloverSlider(
                value = draft,
                onValueChange = { draft = it },
                onValueChangeFinished = { onChange(draft) },
                valueRange = 0f..360f,
                colors = SliderDefaults.colors(
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent,
                    thumbColor = Color.hsv(draft, 0.62f, 0.78f),
                ),
            )
        }
    }
}

@Composable
private fun BookPreview(settings: AppSettings) {
    val palette = settings.bookPalette()
    val family = rememberBookFamily(settings)
    val base = 16.sp
    val sample = stringResource(R.string.book_preview)
    // each space carries the letter spacing too, as a style on it replaces the text's
    val spaced = base * settings.bookFontScale * (settings.bookLetterSpacing + settings.bookWordSpacing)
    val text = remember(sample, spaced) {
        buildAnnotatedString {
            append(sample)
            for (i in sample.indices) if (sample[i] == ' ') addStyle(SpanStyle(letterSpacing = spaced), i, i + 1)
        }
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(20.dp),
        color = palette.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = settings.bookMarginDp.dp, vertical = 16.dp),
            color = palette.text,
            fontFamily = family,
            fontWeight = FontWeight(settings.bookWeight.value),
            letterSpacing = (base * settings.bookFontScale * settings.bookLetterSpacing),
            fontSize = base * settings.bookFontScale,
            lineHeight = base * settings.bookFontScale * settings.bookLineSpacing,
            textAlign = if (settings.bookJustify) TextAlign.Justify else TextAlign.Start,
        )
    }
}
