package com.romanianguy.klover.ui.reader.book

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.romanianguy.klover.R
import com.romanianguy.klover.data.prefs.AppSettings
import com.romanianguy.klover.data.prefs.BookFont
import com.romanianguy.klover.data.prefs.CustomFonts
import com.romanianguy.klover.data.prefs.PrefKeys
import com.romanianguy.klover.data.prefs.fontLabel
import com.romanianguy.klover.ui.common.ChoiceButtonRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

// OpenDyslexic with its four styles, as shipped (the licence is in assets/licenses)
private val OpenDyslexic = FontFamily(
    Font(R.font.opendyslexic_regular, FontWeight.Normal),
    Font(R.font.opendyslexic_bold, FontWeight.Bold),
    Font(R.font.opendyslexic_italic, FontWeight.Normal, FontStyle.Italic),
    Font(R.font.opendyslexic_bold_italic, FontWeight.Bold, FontStyle.Italic),
)

private fun BookFont.composeFamily(): FontFamily = when (this) {
    BookFont.Serif -> FontFamily.Serif
    BookFont.Sans -> FontFamily.SansSerif
    BookFont.Mono -> FontFamily.Monospace
    BookFont.Dyslexic -> OpenDyslexic
}

// the imported font when there is one and its file is still there, else the built-in
@Composable
fun rememberBookFamily(prefs: AppSettings): FontFamily {
    val fonts = koinInject<CustomFonts>()
    val names by fonts.names.collectAsStateWithLifecycle()
    return remember(prefs.bookFont, prefs.bookFontFile, names) {
        fonts.file(prefs.bookFontFile)?.let { FontFamily(Font(it)) } ?: prefs.bookFont.composeFamily()
    }
}

// a built-in typeface or an imported file
private data class FontChoice(val builtIn: BookFont?, val file: String?)

@Composable
fun BookFontPicker(prefs: AppSettings, onSet: (Preferences.Key<String>, String) -> Unit, modifier: Modifier = Modifier) {
    val fonts = koinInject<CustomFonts>()
    val imported by fonts.names.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val name = withContext(Dispatchers.IO) {
                fonts.import(displayName(context, uri)) { context.contentResolver.openInputStream(uri) }
            }
            if (name != null) {
                onSet(PrefKeys.BOOK_FONT_FILE, name)
            } else {
                Toast.makeText(context, R.string.book_font_failed, Toast.LENGTH_LONG).show()
            }
        }
    }
    val active = prefs.bookFontFile.takeIf { it in imported }
    val choices = BookFont.entries.map { FontChoice(it, null) } + imported.map { FontChoice(null, it) }
    val selected = if (active != null) FontChoice(null, active) else FontChoice(prefs.bookFont, null)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ChoiceButtonRow(
            options = choices,
            selected = selected,
            onSelect = { choice ->
                if (choice.file != null) {
                    onSet(PrefKeys.BOOK_FONT_FILE, choice.file)
                } else if (choice.builtIn != null) {
                    onSet(PrefKeys.BOOK_FONT_FILE, "")
                    onSet(PrefKeys.BOOK_FONT, choice.builtIn.name)
                }
            },
            key = { it.file ?: it.builtIn.toString() },
            contentPadding = PaddingValues(0.dp),
        ) { choice ->
            Text(
                choice.file?.let(::fontLabel) ?: stringResource(
                    when (choice.builtIn) {
                        BookFont.Sans -> R.string.book_font_sans
                        BookFont.Mono -> R.string.book_font_mono
                        BookFont.Dyslexic -> R.string.book_font_dyslexic
                        else -> R.string.book_font_serif
                    },
                ),
                maxLines = 1,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { picker.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.book_font_add)) }
            if (active != null) {
                TextButton(onClick = {
                    onSet(PrefKeys.BOOK_FONT_FILE, "")
                    fonts.remove(active)
                }) {
                    Text(stringResource(R.string.book_font_remove, fontLabel(active)), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

private fun displayName(context: Context, uri: Uri): String? =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment
