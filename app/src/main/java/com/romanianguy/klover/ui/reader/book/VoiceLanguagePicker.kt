package com.romanianguy.klover.ui.reader.book

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.romanianguy.klover.R
import com.romanianguy.klover.ui.common.ChoiceButtonRow

// follow the book (its text, then what Kavita says), or fix the voice to one language
@Composable
fun VoiceLanguagePicker(selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val auto = stringResource(R.string.read_aloud_language_auto)
    ChoiceButtonRow(
        options = listOf("") + SPEECH_LANGUAGES,
        selected = selected.takeIf { it in SPEECH_LANGUAGES } ?: "",
        onSelect = onSelect,
        key = { it },
        modifier = modifier,
        contentPadding = PaddingValues(0.dp),
    ) { code ->
        Text(if (code.isEmpty()) auto else languageName(code), maxLines = 1)
    }
}
