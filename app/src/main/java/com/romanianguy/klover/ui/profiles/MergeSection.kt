package com.romanianguy.klover.ui.profiles

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.romanianguy.klover.R
import com.romanianguy.klover.data.profiles.ProfileStore
import com.romanianguy.klover.data.profiles.SavedProfile
import com.romanianguy.klover.data.profiles.sameServer
import com.romanianguy.klover.data.servers.MergeStore
import org.koin.compose.koinInject

// profiles on different servers can be merged into one: one library, one set of statistics
@Composable
fun MergeSection(profile: SavedProfile, modifier: Modifier = Modifier) {
    val store = koinInject<ProfileStore>()
    val merges = koinInject<MergeStore>()
    val all by store.profiles.collectAsState()
    val groups by merges.groups.collectAsState()
    if (all.size < 2) return
    val group = groups.firstOrNull { profile.key in it.keys }
    val members = group?.keys?.mapNotNull { key -> all.firstOrNull { it.key == key } }.orEmpty()
    val others = members.filter { it.key != profile.key }
    // a server that is already in the group, or the profile's own, is not offered again
    val taken = members.ifEmpty { listOf(profile) }
    val candidates = all.filter { other -> taken.none { sameServer(it.serverUrl, other.serverUrl) } }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.profile_merge_title), style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(R.string.profile_merge_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (group != null) {
            Text(stringResource(R.string.profile_merged_with), style = MaterialTheme.typography.labelLarge)
            others.forEach { Member(it) }
            TextButton(onClick = { merges.unmerge(profile.key) }) { Text(stringResource(R.string.profile_unmerge)) }
        }
        if (candidates.isEmpty() && group == null) {
            Text(
                stringResource(R.string.profile_merge_none),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (candidates.isNotEmpty()) {
            var chosen by remember(profile.key, groups) { mutableStateOf(emptyList<String>()) }
            Text(stringResource(R.string.profile_merge_with), style = MaterialTheme.typography.labelLarge)
            candidates.forEach { other ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Checkbox) {
                            chosen = if (other.key in chosen) chosen - other.key else chosen + other.key
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Checkbox(checked = other.key in chosen, onCheckedChange = null)
                    Member(other)
                }
            }
            FilledTonalButton(
                enabled = chosen.isNotEmpty(),
                onClick = {
                    merges.merge(listOf(profile.key) + chosen)
                    chosen = emptyList()
                },
            ) { Text(stringResource(R.string.profile_merge_action)) }
        }
    }
}

@Composable
private fun Member(profile: SavedProfile) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        MemberAvatar(profile)
        Column {
            Text(profile.displayName, style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(
                    R.string.profile_account_line,
                    profile.username,
                    profile.serverUrl.removePrefix("https://").removePrefix("http://"),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
    }
}

@Composable
private fun MemberAvatar(profile: SavedProfile) {
    Box {
        ProfileAvatar(profile, size = 44.dp)
        ServerBadge(profile.kind, 18.dp, Modifier.align(Alignment.BottomEnd))
    }
}
