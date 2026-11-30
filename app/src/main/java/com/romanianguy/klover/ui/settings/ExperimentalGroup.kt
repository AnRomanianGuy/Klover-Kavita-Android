package com.romanianguy.klover.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.romanianguy.klover.R
import com.romanianguy.klover.data.prefs.AppSettings
import com.romanianguy.klover.data.prefs.PrefKeys
import com.romanianguy.klover.data.prefs.VerticalEnglish
import com.romanianguy.klover.data.prefs.VerticalText
import com.romanianguy.klover.ui.common.ConnectedChoiceGroup
import com.romanianguy.klover.ui.common.CookieBadge
import com.romanianguy.klover.ui.common.reveal

// features that are not finished: they can be slow, use more battery and memory, and show text wrong
@Composable
internal fun ExperimentalGroup(settings: AppSettings, vm: SettingsViewModel) {
    // the same card as the warning on the bug report sheet: tonal, rounded, with the cookie badge
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).reveal(5),
    ) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
            CookieBadge(Icons.Outlined.Science, MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError, size = 40)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.experimental_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.experimental_body), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    SettingsGroup(R.string.experimental_vertical, Modifier.reveal(6)) {
        Text(
            stringResource(R.string.experimental_vertical_hint),
            Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChoiceSetting(null) {
            ConnectedChoiceGroup(VerticalText.entries, settings.verticalText, { vm.setEnum(PrefKeys.VERTICAL_TEXT, it) }) {
                Text(
                    stringResource(
                        when (it) {
                            VerticalText.Off -> R.string.experimental_vertical_off
                            VerticalText.Books -> R.string.experimental_vertical_books
                            VerticalText.All -> R.string.experimental_vertical_all
                        },
                    ),
                    maxLines = 1,
                )
            }
        }
        ChoiceSetting(R.string.experimental_english) {
            ConnectedChoiceGroup(VerticalEnglish.entries, settings.verticalEnglish, { vm.setEnum(PrefKeys.VERTICAL_ENGLISH, it) }) {
                Text(
                    stringResource(
                        when (it) {
                            VerticalEnglish.Letters -> R.string.experimental_english_letters
                            VerticalEnglish.Words -> R.string.experimental_english_words
                            VerticalEnglish.Sideways -> R.string.experimental_english_sideways
                        },
                    ),
                    maxLines = 1,
                )
            }
        }
        Text(
            stringResource(R.string.experimental_vertical_limits),
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    SettingsGroup(R.string.experimental_guided, Modifier.reveal(7)) {
        Text(
            stringResource(R.string.experimental_guided_hint),
            Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SwitchSetting(
            title = R.string.experimental_guided,
            checked = settings.guidedView,
            onChange = { vm.set(PrefKeys.GUIDED_VIEW, it) },
        )
        SwitchSetting(
            title = R.string.experimental_outline,
            hint = R.string.experimental_outline_hint,
            checked = settings.outlinePanels,
            enabled = settings.guidedView,
            onChange = { vm.set(PrefKeys.OUTLINE_PANELS, it) },
        )
        Text(
            stringResource(R.string.experimental_guided_limits),
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
