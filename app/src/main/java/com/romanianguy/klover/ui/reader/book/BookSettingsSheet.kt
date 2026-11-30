package com.romanianguy.klover.ui.reader.book

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.romanianguy.klover.R
import com.romanianguy.klover.data.prefs.AppSettings
import com.romanianguy.klover.data.prefs.BOOK_LETTER_SPACING_RANGE
import com.romanianguy.klover.data.prefs.BOOK_WORD_SPACING_RANGE
import com.romanianguy.klover.data.prefs.BOOK_MARGIN_RANGE
import com.romanianguy.klover.data.prefs.BOOK_PAD_RANGE
import com.romanianguy.klover.data.prefs.BookWeight
import com.romanianguy.klover.data.prefs.InfoBarKind
import com.romanianguy.klover.data.prefs.PageTurn
import com.romanianguy.klover.data.prefs.ParagraphSpacing
import com.romanianguy.klover.data.prefs.PrefKeys
import com.romanianguy.klover.ui.common.ConnectedChoiceGroup
import com.romanianguy.klover.ui.common.KloverSlider
import com.romanianguy.klover.ui.common.KloverSwitch
import com.romanianguy.klover.ui.reader.InfoBarChips
import com.romanianguy.klover.ui.reader.PageModeSelector
import com.romanianguy.klover.ui.reader.ReaderViewModel
import com.romanianguy.klover.ui.settings.labelRes
import kotlin.math.roundToInt

@Composable
internal fun BookSettingsSheet(
    prefs: AppSettings,
    dualActive: Boolean,
    ownLook: Boolean,
    viewModel: ReaderViewModel,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column {
            SwitchRow(R.string.book_own_look, ownLook) { viewModel.setOwnBookLook(it) }
            Text(
                stringResource(R.string.book_own_look_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // sliders commit on release so the page is laid out once
        Text(stringResource(R.string.book_text_size), style = MaterialTheme.typography.titleSmall)
        var draft by remember(prefs.bookFontScale) { mutableFloatStateOf(prefs.bookFontScale) }
        KloverSlider(
            value = draft,
            onValueChange = { draft = it },
            onValueChangeFinished = { viewModel.setBookFontScale(draft) },
            valueRange = 0.7f..2.2f,
        )
        Text(
            text = "${(draft * 100).roundToInt()} %",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Text(stringResource(R.string.book_line_spacing), style = MaterialTheme.typography.titleSmall)
        var spacing by remember(prefs.bookLineSpacing) { mutableFloatStateOf(prefs.bookLineSpacing) }
        KloverSlider(
            value = spacing,
            onValueChange = { spacing = it },
            onValueChangeFinished = { viewModel.setPref(PrefKeys.BOOK_LINE_SPACING, spacing) },
            valueRange = 1.2f..2.2f,
        )

        Text(stringResource(R.string.book_letter_spacing), style = MaterialTheme.typography.titleSmall)
        var tracking by remember(prefs.bookLetterSpacing) { mutableFloatStateOf(prefs.bookLetterSpacing) }
        KloverSlider(
            value = tracking,
            onValueChange = { tracking = it },
            onValueChangeFinished = { viewModel.setPref(PrefKeys.BOOK_LETTER_SPACING, tracking) },
            valueRange = BOOK_LETTER_SPACING_RANGE,
        )

        Text(stringResource(R.string.book_word_spacing), style = MaterialTheme.typography.titleSmall)
        var gaps by remember(prefs.bookWordSpacing) { mutableFloatStateOf(prefs.bookWordSpacing) }
        KloverSlider(
            value = gaps,
            onValueChange = { gaps = it },
            onValueChangeFinished = { viewModel.setPref(PrefKeys.BOOK_WORD_SPACING, gaps) },
            valueRange = BOOK_WORD_SPACING_RANGE,
        )

        Text(stringResource(R.string.book_font), style = MaterialTheme.typography.titleSmall)
        BookFontPicker(prefs, onSet = { key, value -> viewModel.setPref(key, value) })

        Text(stringResource(R.string.book_weight), style = MaterialTheme.typography.titleSmall)
        ConnectedChoiceGroup(BookWeight.entries, prefs.bookWeight, { viewModel.setPrefEnum(PrefKeys.BOOK_WEIGHT, it) }) {
            Text(
                stringResource(
                    when (it) {
                        BookWeight.Light -> R.string.book_weight_light
                        BookWeight.Regular -> R.string.book_weight_regular
                        BookWeight.Medium -> R.string.book_weight_medium
                        BookWeight.Bold -> R.string.book_weight_bold
                    },
                ),
                maxLines = 1,
            )
        }

        DpSlider(R.string.book_margins, prefs.bookMarginDp, BOOK_MARGIN_RANGE) { viewModel.setPref(PrefKeys.BOOK_MARGIN_DP, it) }
        DpSlider(R.string.book_margin_top, prefs.bookTopPadDp, BOOK_PAD_RANGE) { viewModel.setPref(PrefKeys.BOOK_TOP_PAD, it) }
        DpSlider(R.string.book_margin_bottom, prefs.bookBottomPadDp, BOOK_PAD_RANGE) {
            viewModel.setPref(PrefKeys.BOOK_BOTTOM_PAD, it)
        }

        Text(stringResource(R.string.book_theme), style = MaterialTheme.typography.titleSmall)
        BookThemeSection(
            prefs,
            onTheme = { viewModel.setPrefEnum(PrefKeys.BOOK_THEME, it) },
            onColor = { key, argb -> viewModel.setPref(key, argb) },
        )

        Text(stringResource(R.string.book_paragraphs), style = MaterialTheme.typography.titleSmall)
        ConnectedChoiceGroup(
            ParagraphSpacing.entries,
            prefs.bookParagraphs,
            { viewModel.setPrefEnum(PrefKeys.BOOK_PARAGRAPHS, it) },
        ) {
            Text(
                stringResource(
                    when (it) {
                        ParagraphSpacing.Book -> R.string.paragraphs_book
                        ParagraphSpacing.Tight -> R.string.paragraphs_tight
                        ParagraphSpacing.Normal -> R.string.paragraphs_normal
                        ParagraphSpacing.Wide -> R.string.paragraphs_wide
                    },
                ),
                maxLines = 1,
            )
        }

        SwitchRow(R.string.book_justify, prefs.bookJustify) { viewModel.setPref(PrefKeys.BOOK_JUSTIFY, it) }
        SwitchRow(R.string.book_hyphenate, prefs.bookHyphenate) { viewModel.setPref(PrefKeys.BOOK_HYPHENATE, it) }
        SwitchRow(R.string.book_indent, prefs.bookIndent) { viewModel.setPref(PrefKeys.BOOK_INDENT, it) }
        SwitchRow(R.string.book_styles, prefs.bookStyles) { viewModel.setPref(PrefKeys.BOOK_STYLES, it) }
        SwitchRow(R.string.reader_show_page_number, prefs.showPageNumber) { viewModel.setPref(PrefKeys.SHOW_PAGE_NUMBER, it) }

        Text(stringResource(R.string.reader_page_turn), style = MaterialTheme.typography.titleSmall)
        ConnectedChoiceGroup(
            PageTurn.entries.filter { dualActive || it != PageTurn.Flip },
            prefs.pageTurn,
            { viewModel.setPrefEnum(PrefKeys.PAGE_TURN, it) },
        ) {
            Text(stringResource(it.labelRes()), maxLines = 1)
        }

        Text(stringResource(R.string.reader_footer), style = MaterialTheme.typography.titleSmall)
        InfoBarChips(InfoBarKind.Book, prefs, onSet = { key, value -> viewModel.setPref(key, value) })

        PercentSlider(R.string.reader_brightness, prefs.readerBrightness, zeroLabel = R.string.reader_brightness_system) {
            viewModel.setPref(PrefKeys.READER_BRIGHTNESS, it)
        }
        PercentSlider(R.string.reader_warmth, prefs.readerWarmth) { viewModel.setPref(PrefKeys.READER_WARMTH, it) }

        Text(stringResource(R.string.read_aloud_language), style = MaterialTheme.typography.titleSmall)
        VoiceLanguagePicker(prefs.ttsLanguage, onSelect = { viewModel.setPref(PrefKeys.TTS_LANGUAGE, it) })

        PageModeSelector(prefs.pageMode, dualActive, viewModel::setPageMode)
    }
}

// sliders commit on release so the page is laid out once
@Composable
private fun DpSlider(title: Int, value: Int, range: IntRange, onCommit: (Int) -> Unit) {
    var draft by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Text(
        "${stringResource(title)} - ${stringResource(R.string.book_margin_value, draft.roundToInt())}",
        style = MaterialTheme.typography.titleSmall,
    )
    KloverSlider(
        value = draft,
        onValueChange = { draft = it },
        onValueChangeFinished = { onCommit(draft.roundToInt()) },
        valueRange = range.first.toFloat()..range.last.toFloat(),
    )
}

// a share from 0 to 1 shown as a percent, saved when the finger lifts
@Composable
private fun PercentSlider(title: Int, value: Float, zeroLabel: Int? = null, onCommit: (Float) -> Unit) {
    var draft by remember(value) { mutableFloatStateOf(value) }
    val shown = if (draft < 0.05f && zeroLabel != null) stringResource(zeroLabel) else "${(draft * 100).roundToInt()}%"
    Text("${stringResource(title)} - $shown", style = MaterialTheme.typography.titleSmall)
    KloverSlider(value = draft, onValueChange = { draft = it }, onValueChangeFinished = { onCommit(draft) }, valueRange = 0f..1f)
}

@Composable
private fun SwitchRow(title: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        KloverSwitch(checked = checked, onCheckedChange = onChange)
    }
}
