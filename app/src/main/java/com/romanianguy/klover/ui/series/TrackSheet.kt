package com.romanianguy.klover.ui.series

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.romanianguy.klover.R
import com.romanianguy.klover.data.tracking.TrackMedia
import com.romanianguy.klover.data.tracking.TrackStatus
import com.romanianguy.klover.ui.common.CoverImage
import com.romanianguy.klover.ui.common.PageSheet
import kotlinx.coroutines.delay
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

// the "Track on AniList" sheet: pick the AniList entry a series is, then say where you are in it
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrackSheet(seriesId: Int, title: String, onDismiss: () -> Unit) {
    val vm: TrackViewModel = koinViewModel(key = "track-$seriesId") { parametersOf(seriesId) }
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.start() }
    PageSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.track_title), style = MaterialTheme.typography.titleLarge)
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            when {
                !state.connected -> Text(
                    stringResource(R.string.track_connect_first),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                state.link == null -> Search(title, state, vm)
                else -> Linked(state, vm)
            }
            if (state.problem) {
                Text(stringResource(R.string.track_problem), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun Search(title: String, state: TrackUiState, vm: TrackViewModel) {
    var text by rememberSaveable { mutableStateOf(title) }
    var first by remember { mutableStateOf(true) }
    // the title is looked up at once; what is typed after that, when the typing pauses
    LaunchedEffect(text) {
        if (!first) delay(500)
        first = false
        vm.search(text)
    }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text(stringResource(R.string.track_search)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        modifier = Modifier.fillMaxWidth(),
    )
    if (state.results.isEmpty() && !state.busy && state.query.isNotBlank() && !state.problem) {
        Text(stringResource(R.string.track_nothing_found), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    state.results.forEach { media -> MediaRow(media, Modifier.clickable { vm.pick(media) }) }
}

@Composable
private fun MediaRow(media: TrackMedia, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CoverImage(media.cover, contentDescription = null, modifier = Modifier.width(48.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(media.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
            val detail = listOfNotNull(
                media.format?.lowercase()?.replace('_', ' ')?.replaceFirstChar { it.uppercase() },
                media.chapters?.let { "$it ch" },
                media.volumes?.let { "$it vol" },
            ).joinToString(" · ")
            if (detail.isNotEmpty()) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Linked(state: TrackUiState, vm: TrackViewModel) {
    val link = state.link ?: return
    val media = state.tracked?.media
    val entry = state.tracked?.entry
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        CoverImage(media?.cover ?: link.cover, contentDescription = null, modifier = Modifier.width(56.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(media?.title ?: link.title, style = MaterialTheme.typography.titleMedium, maxLines = 3)
            Text(
                stringResource(R.string.track_linked_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = vm::unlink) { Text(stringResource(R.string.track_unlink)) }
    }
    if (state.tracked == null) return
    if (entry == null) {
        Text(stringResource(R.string.track_not_listed), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TrackStatus.entries.forEach { status ->
            FilterChip(
                selected = entry?.status == status,
                onClick = { vm.setStatus(status) },
                label = { Text(stringResource(status.labelRes())) },
            )
        }
    }
    Stepper(
        label = stringResource(R.string.track_chapters),
        value = (entry?.progress ?: 0).toString() + (media?.chapters?.let { " / $it" } ?: ""),
        onLess = { vm.setProgress((entry?.progress ?: 0) - 1) },
        onMore = { vm.setProgress((entry?.progress ?: 0) + 1) },
    )
    if (media?.volumes != null || (entry?.progressVolumes ?: 0) > 0) {
        Stepper(
            label = stringResource(R.string.track_volumes),
            value = (entry?.progressVolumes ?: 0).toString() + (media?.volumes?.let { " / $it" } ?: ""),
            onLess = { vm.setVolumes((entry?.progressVolumes ?: 0) - 1) },
            onMore = { vm.setVolumes((entry?.progressVolumes ?: 0) + 1) },
        )
    }
    Stepper(
        label = stringResource(R.string.track_score),
        value = entry?.score?.takeIf { it > 0 }?.let(::scoreText) ?: stringResource(R.string.track_no_score),
        onLess = { vm.setScore((entry?.score ?: 0) / 10 - 1) },
        onMore = { vm.setScore((entry?.score ?: 0) / 10 + 1) },
    )
    if (entry != null) {
        TextButton(onClick = vm::removeFromList) {
            Text(stringResource(R.string.track_remove), color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun Stepper(label: String, value: String, onLess: () -> Unit, onMore: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        IconButton(onClick = onLess) {
            Icon(Icons.Filled.Remove, contentDescription = stringResource(R.string.track_less))
        }
        Text(value, Modifier.widthIn(min = 64.dp), style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = onMore) {
            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.track_more))
        }
    }
}

// 85 out of 100 is "8.5", 80 is "8"
internal fun scoreText(score: Int): String = if (score % 10 == 0) (score / 10).toString() else "%.1f".format(score / 10f)

private fun TrackStatus.labelRes(): Int = when (this) {
    TrackStatus.Reading -> R.string.track_status_reading
    TrackStatus.Planning -> R.string.track_status_planning
    TrackStatus.Completed -> R.string.track_status_completed
    TrackStatus.Paused -> R.string.track_status_paused
    TrackStatus.Dropped -> R.string.track_status_dropped
    TrackStatus.Repeating -> R.string.track_status_repeating
}
