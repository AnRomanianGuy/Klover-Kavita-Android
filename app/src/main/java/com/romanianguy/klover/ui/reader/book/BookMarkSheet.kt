package com.romanianguy.klover.ui.reader.book

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.romanianguy.klover.R
import com.romanianguy.klover.data.history.BookHighlight
import com.romanianguy.klover.ui.common.LocalAppSettings
import com.romanianguy.klover.ui.reader.NoteDialog

// what can be done with a highlight: its colour, its note, copying or sharing it, taking it off
@Composable
internal fun HighlightEditor(
    mark: BookHighlight,
    askNote: Boolean,
    onColour: (Int) -> Unit,
    onNote: (String) -> Unit,
    onRemove: () -> Unit,
) {
    val context = LocalContext.current
    var writing by remember { mutableStateOf(askNote) }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(mark.text, style = MaterialTheme.typography.bodyLarge, maxLines = 8, overflow = TextOverflow.Ellipsis)
        ColourDots(selected = mark.color, onPick = onColour)
        if (mark.note.isNotBlank()) {
            Text(mark.note, style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { writing = true }) {
                Text(stringResource(if (mark.note.isBlank()) R.string.book_mark_note_add else R.string.book_mark_note_edit))
            }
            TextButton(onClick = { copyText(context, withNote(mark)) }) { Text(stringResource(R.string.select_copy)) }
            TextButton(onClick = { shareText(context, withNote(mark)) }) { Text(stringResource(R.string.select_share)) }
            TextButton(onClick = onRemove) { Text(stringResource(R.string.book_notes_remove)) }
        }
    }
    if (writing) {
        NoteDialog(
            initial = mark.note,
            onSave = {
                onNote(it)
                writing = false
            },
            onSkip = { writing = false },
            title = stringResource(R.string.book_mark_note_title),
            hint = stringResource(R.string.book_mark_note_hint),
            skip = stringResource(R.string.action_cancel),
        )
    }
}

// the quoted words, and under them the note when there is one
internal fun withNote(mark: BookHighlight): String = if (mark.note.isBlank()) mark.text else mark.text + "\n\n" + mark.note

// all the marks of a book as plain text to send somewhere: in reading order, each quote with its note under it
internal fun marksAsText(header: String, marks: List<BookHighlight>): String =
    header + "\n\n" + marks.sortedWith(compareBy({ it.section }, { it.from })).joinToString("\n\n") { withNote(it) }

// steps through the matches of a search while the page is marked with them
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SearchStepper(
    visible: Boolean,
    index: Int,
    total: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = LocalAppSettings.current.motionStyle
    val bottom = WindowInsets.systemBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    AnimatedVisibility(
        visible = visible,
        modifier = modifier.padding(bottom = bottom + 12.dp, start = 16.dp, end = 16.dp),
        enter = popIn(motion),
        exit = popOut(motion),
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 3.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrevious) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.book_search_previous))
                }
                Text(
                    stringResource(R.string.book_search_count, index + 1, total),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                IconButton(onClick = onNext) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.book_search_next))
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.book_search_close))
                }
            }
        }
    }
}
