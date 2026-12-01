package com.romanianguy.klover.ui.reader.book

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.romanianguy.klover.R
import com.romanianguy.klover.data.history.BookHighlight
import com.romanianguy.klover.data.repo.TocEntry

internal const val TAB_CONTENTS = 0
internal const val TAB_SEARCH = 1
internal const val TAB_NOTES = 2

// the colours a passage can be marked in, with enough see-through left for the text to read on any page
private val HIGHLIGHTS = listOf(Color(0x66FFD54F), Color(0x6681C784), Color(0x6664B5F6), Color(0x66F48FB1))
private val SWATCHES = listOf(Color(0xFFFFD54F), Color(0xFF81C784), Color(0xFF64B5F6), Color(0xFFF48FB1))

internal fun highlightColor(index: Int): Color = HIGHLIGHTS[index.mod(HIGHLIGHTS.size)]

internal val HIGHLIGHT_COUNT = HIGHLIGHTS.size

private val COLOUR_NAMES = listOf(
    R.string.book_mark_colour_yellow,
    R.string.book_mark_colour_green,
    R.string.book_mark_colour_blue,
    R.string.book_mark_colour_pink,
)

// the contents, a search through the whole book, and what the reader has marked, in one sheet
@Composable
internal fun BookSheet(
    tab: Int,
    onTab: (Int) -> Unit,
    loadContents: suspend () -> List<TocEntry>,
    currentSection: Int,
    onSection: (Int) -> Unit,
    search: BookSearch,
    onHit: (Int) -> Unit,
    sections: Int,
    marks: List<BookHighlight>,
    onMark: (BookHighlight) -> Unit,
    onRemove: (BookHighlight) -> Unit,
    onShareMarks: () -> Unit,
) {
    Column(Modifier.imePadding().heightIn(min = 420.dp)) {
        PrimaryTabRow(selectedTabIndex = tab, containerColor = Color.Transparent) {
            Tab(selected = tab == TAB_CONTENTS, onClick = { onTab(TAB_CONTENTS) }, text = { Text(stringResource(R.string.book_contents)) })
            Tab(selected = tab == TAB_SEARCH, onClick = { onTab(TAB_SEARCH) }, text = { Text(stringResource(R.string.book_tab_search)) })
            Tab(selected = tab == TAB_NOTES, onClick = { onTab(TAB_NOTES) }, text = { Text(stringResource(R.string.book_tab_notes)) })
        }
        when (tab) {
            TAB_CONTENTS -> TableOfContents(loadContents, currentSection, onSection)
            TAB_SEARCH -> SearchTab(search, sections, onHit)
            else -> NotesTab(marks, sections, onMark, onRemove, onShareMarks)
        }
    }
}

@Composable
private fun SearchTab(search: BookSearch, sections: Int, onHit: (Int) -> Unit) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { if (search.query.isEmpty()) focus.requestFocus() }
    OutlinedTextField(
        value = search.query,
        onValueChange = { search.query = it.take(MAX_QUERY) },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).focusRequester(focus),
        placeholder = { Text(stringResource(R.string.book_search_hint)) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = {
            if (search.query.isNotEmpty()) {
                IconButton(onClick = { search.query = "" }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.book_search_clear))
                }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
    )
    val typed = search.query.trim()
    if (search.running) {
        LinearProgressIndicator(
            progress = { search.scanned / sections.coerceAtLeast(1).toFloat() },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        Text(
            stringResource(R.string.book_search_scanning, (search.scanned + 1).coerceAtMost(sections), sections),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }
    when {
        typed.length < 2 -> Note(R.string.book_search_short)
        search.hits.isEmpty() && !search.running -> Note(R.string.book_search_none)
        else -> LazyColumn(Modifier.fillMaxWidth()) {
            itemsIndexed(search.hits) { index, hit ->
                ListItem(
                    modifier = Modifier.clickable { onHit(index) },
                    overlineContent = { Text(stringResource(R.string.book_section_label, hit.section + 1, sections)) },
                    headlineContent = {
                        Text(
                            buildAnnotatedString {
                                append(hit.before)
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold, background = highlightColor(0))) { append(hit.match) }
                                append(hit.after)
                            },
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
            if (search.capped) item { Note(R.string.book_search_capped, MAX_SHOWN) }
            if (search.unread > 0) item { Note(R.string.book_search_unread, search.unread) }
        }
    }
}

private const val MAX_QUERY = 80
private const val MAX_SHOWN = 400

@Composable
private fun Note(res: Int, vararg args: Any) {
    Text(
        stringResource(res, *args),
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun NotesTab(
    marks: List<BookHighlight>,
    sections: Int,
    onMark: (BookHighlight) -> Unit,
    onRemove: (BookHighlight) -> Unit,
    onShare: () -> Unit,
) {
    if (marks.isEmpty()) {
        Note(R.string.book_notes_empty)
        return
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = onShare) { Text(stringResource(R.string.book_notes_share)) }
    }
    LazyColumn(Modifier.fillMaxWidth()) {
        itemsIndexed(marks, key = { _, m -> m.id }) { _, mark ->
            ListItem(
                modifier = Modifier.clickable { onMark(mark) },
                leadingContent = {
                    Box(Modifier.size(5.dp, 44.dp).clip(CircleShape).background(SWATCHES[mark.color.mod(SWATCHES.size)]))
                },
                overlineContent = { Text(stringResource(R.string.book_section_label, mark.section + 1, sections)) },
                headlineContent = { Text(mark.text, maxLines = 3, overflow = TextOverflow.Ellipsis) },
                supportingContent = if (mark.note.isBlank()) null else {
                    { Text(mark.note, maxLines = 3, overflow = TextOverflow.Ellipsis, fontStyle = FontStyle.Italic) }
                },
                trailingContent = {
                    IconButton(onClick = { onRemove(mark) }) {
                        Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.book_notes_remove))
                    }
                },
            )
            HorizontalDivider()
        }
    }
}

// the colours as round swatches, the one in use ringed
@Composable
internal fun ColourDots(selected: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until HIGHLIGHT_COUNT) {
            val name = stringResource(COLOUR_NAMES[i])
            // the touch area is the 48 dp a finger needs, the colour inside it is smaller; it is one choice out of several
            Box(
                Modifier
                    .size(48.dp)
                    .selectable(selected = i == selected, role = Role.RadioButton) { onPick(i) }
                    .semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(SWATCHES[i]), contentAlignment = Alignment.Center) {
                    if (i == selected) {
                        Box(Modifier.size(14.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface))
                    }
                }
            }
        }
    }
}
