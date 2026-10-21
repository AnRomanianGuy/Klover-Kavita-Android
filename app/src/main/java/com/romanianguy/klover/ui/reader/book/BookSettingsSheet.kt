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
import androidx.compose.material3.Switch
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
import com.romanianguy.klover.data.prefs.BookFont
import com.romanianguy.klover.data.prefs.BookMargins
import com.romanianguy.klover.data.prefs.PrefKeys
import com.romanianguy.klover.ui.common.ConnectedChoiceGroup
import com.romanianguy.klover.ui.common.KloverSlider
import com.romanianguy.klover.ui.reader.PageModeSelector
import com.romanianguy.klover.ui.reader.ReaderViewModel
import kotlin.math.roundToInt

@Composable
internal fun BookSettingsSheet(
    prefs: AppSettings,
    dualActive: Boolean,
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

        Text(stringResource(R.string.book_font), style = MaterialTheme.typography.titleSmall)
        ConnectedChoiceGroup(BookFont.entries, prefs.bookFont, { viewModel.setPrefEnum(PrefKeys.BOOK_FONT, it) }) {
            Text(
                stringResource(
                    when (it) {
                        BookFont.Serif -> R.string.book_font_serif
                        BookFont.Sans -> R.string.book_font_sans
                        BookFont.Mono -> R.string.book_font_mono
                    },
                ),
                maxLines = 1,
            )
        }

        Text(stringResource(R.string.book_margins), style = MaterialTheme.typography.titleSmall)
        ConnectedChoiceGroup(
            BookMargins.entries,
            prefs.bookMargins,
            { viewModel.setPrefEnum(PrefKeys.BOOK_MARGINS, it) },
        ) {
            Text(
                stringResource(
                    when (it) {
                        BookMargins.Narrow -> R.string.book_margins_narrow
                        BookMargins.Normal -> R.string.book_margins_normal
                        BookMargins.Wide -> R.string.book_margins_wide
                    },
                ),
                maxLines = 1,
            )
        }

        Text(stringResource(R.string.book_theme), style = MaterialTheme.typography.titleSmall)
        BookThemePicker(prefs.bookTheme, onSelect = { viewModel.setPrefEnum(PrefKeys.BOOK_THEME, it) })

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.book_justify), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Switch(checked = prefs.bookJustify, onCheckedChange = { viewModel.setPref(PrefKeys.BOOK_JUSTIFY, it) })
        }

        PageModeSelector(prefs.pageMode, dualActive, viewModel::setPageMode)
    }
}
