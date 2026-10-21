package com.romanianguy.klover.ui.reader.book

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.romanianguy.klover.R
import com.romanianguy.klover.data.repo.TocEntry
import com.romanianguy.klover.ui.common.Loadable
import com.romanianguy.klover.ui.common.LoadingState
import com.romanianguy.klover.ui.common.loadable

@Composable
internal fun TableOfContents(
    load: suspend () -> List<TocEntry>,
    currentSection: Int,
    onSelect: (Int) -> Unit,
) {
    var entries by remember { mutableStateOf<Loadable<List<TocEntry>>>(Loadable.Loading) }
    LaunchedEffect(Unit) { entries = loadable { load() } }

    when (val state = entries) {
        Loadable.Loading -> LoadingState(Modifier.padding(48.dp))
        is Loadable.Failed -> Text(
            text = stringResource(R.string.book_no_contents),
            modifier = Modifier.padding(24.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        is Loadable.Ready -> LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
            itemsIndexed(state.value) { _, entry ->
                val current = entry.page == currentSection
                ListItem(
                    modifier = Modifier
                        .clickable { onSelect(entry.page) }
                        .padding(start = (entry.depth * 16).dp),
                    content = { Text(entry.title.ifBlank { stringResource(R.string.book_untitled_section) }) },
                    colors = ListItemDefaults.colors(
                        containerColor = if (current) MaterialTheme.colorScheme.secondaryContainer
                        else Color.Transparent,
                    ),
                )
            }
        }
    }
}
