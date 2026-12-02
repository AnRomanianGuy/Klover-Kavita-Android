package com.romanianguy.klover.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.romanianguy.klover.R
import com.romanianguy.klover.data.profiles.ProfileStore
import com.romanianguy.klover.data.servers.MergeStore
import com.romanianguy.klover.ui.common.ErrorState
import com.romanianguy.klover.ui.common.LoadingState
import com.romanianguy.klover.ui.common.LocalAppSettings
import com.romanianguy.klover.ui.common.SeriesCard
import com.romanianguy.klover.ui.common.reveal
import com.romanianguy.klover.ui.navigation.LocalFloatingBarInset
import com.romanianguy.klover.ui.profiles.ProfileButton
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

// the Library of a merged profile: every merged server's series by name, a series on several servers as one card with a badge
// for each. Filters and sorting other than by name are not here yet
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MergedLibraryScreen(
    onOpenSeries: (Int) -> Unit,
    modifier: Modifier = Modifier,
    wantToRead: Boolean = false,
    viewModel: MergedLibraryViewModel = koinViewModel(key = if (wantToRead) "merged-want-to-read" else "merged-library") {
        parametersOf(wantToRead)
    },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val active by koinInject<ProfileStore>().activeKey.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.onShown() }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (wantToRead) R.string.nav_want_to_read else R.string.library_title)) },
                actions = { ProfileButton() },
                scrollBehavior = scrollBehavior,
            )
        },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SearchField(
                value = state.query,
                onValueChange = viewModel::onQueryChange,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            if (state.unreachable.isNotEmpty() && state.items.isNotEmpty()) {
                Text(
                    stringResource(R.string.merged_unreachable, state.unreachable.joinToString()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }
            when {
                state.loadingFirstPage -> LoadingState()
                state.failed -> ErrorState(stringResource(R.string.error_generic), onRetry = viewModel::retry)
                state.items.isEmpty() -> {
                    val searching = state.query.isNotBlank()
                    ErrorState(
                        message = when {
                            searching -> stringResource(R.string.library_no_matches, state.query.trim())
                            wantToRead -> stringResource(R.string.want_to_read_empty)
                            else -> stringResource(R.string.library_empty)
                        },
                        onRetry = null,
                        icon = when {
                            searching -> Icons.Outlined.SearchOff
                            wantToRead -> Icons.Outlined.BookmarkBorder
                            else -> Icons.AutoMirrored.Outlined.LibraryBooks
                        },
                    )
                }
                else -> {
                    val gridState = rememberLazyGridState()
                    LaunchedEffect(gridState, state.items.size) {
                        snapshotFlow {
                            val info = gridState.layoutInfo
                            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 12
                        }.collect { nearEnd -> if (nearEnd) viewModel.loadMore() }
                    }
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(minSize = LocalAppSettings.current.coverSize.minWidthDp.dp),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = 24.dp + LocalFloatingBarInset.current,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(LocalAppSettings.current.gridSpacing.dp.dp),
                        verticalArrangement = Arrangement.spacedBy(LocalAppSettings.current.gridSpacing.dp.dp + 4.dp),
                    ) {
                        itemsIndexed(state.items, key = { _, card -> card.entries.first().ref.let { "${it.profileKey}/${it.id}" } }) { index, card ->
                            val shown = card.primaryFor(active)
                            SeriesCard(
                                modifier = Modifier.animateItem(placementSpec = MaterialTheme.motionScheme.defaultSpatialSpec())
                                    .let { if (index < 12) it.reveal(index) else it },
                                title = card.title,
                                subtitle = null,
                                coverUrl = shown.cover,
                                progress = if (shown.pages > 0 && shown.pagesRead > 0) {
                                    (shown.pagesRead.toFloat() / shown.pages).coerceIn(0f, 1f)
                                } else {
                                    null
                                },
                                onClick = { viewModel.open(card, onOpenSeries) },
                                // the cover only flies to a series that opens right here
                                opensSeries = shown.ref.profileKey == active,
                                openKey = "library-${shown.ref.id}",
                                serverBadges = card.entries.map { it.kind },
                            )
                        }
                        if (state.loadingMore) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    LoadingIndicator()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// the Library tab: the merged one for a merged profile, otherwise the usual one
@Composable
fun LibraryHost(onOpenSeries: (Int) -> Unit, modifier: Modifier = Modifier, wantToRead: Boolean = false) {
    val active by koinInject<ProfileStore>().activeKey.collectAsStateWithLifecycle()
    val groups by koinInject<MergeStore>().groups.collectAsStateWithLifecycle()
    val merged = active != null && groups.any { active in it.keys }
    if (merged) {
        MergedLibraryScreen(onOpenSeries = onOpenSeries, modifier = modifier, wantToRead = wantToRead)
    } else {
        LibraryScreen(onOpenSeries = onOpenSeries, modifier = modifier, wantToRead = wantToRead)
    }
}
