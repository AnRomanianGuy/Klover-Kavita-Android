package com.romanianguy.klover.ui.profiles

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.romanianguy.klover.R
import com.romanianguy.klover.data.servers.ServerKind

@DrawableRes
fun ServerKind.logo(): Int = when (this) {
    ServerKind.Kavita -> R.drawable.ic_server_kavita
    ServerKind.Komga -> R.drawable.ic_server_other
}

@StringRes
fun ServerKind.label(): Int = when (this) {
    ServerKind.Kavita -> R.string.server_kavita
    ServerKind.Komga -> R.string.server_komga
}

// the small round logo of the server something comes from; the artwork is already round and in its own colours
@Composable
fun ServerBadge(kind: ServerKind, size: Dp, modifier: Modifier = Modifier) {
    val name = stringResource(kind.label())
    Image(
        painterResource(kind.logo()),
        contentDescription = name,
        modifier = modifier
            .size(size)
            .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
            .clip(CircleShape),
    )
}

// one badge for every server a series (or merged profile) is on
@Composable
fun ServerBadges(kinds: List<ServerKind>, size: Dp, modifier: Modifier = Modifier) {
    if (kinds.isEmpty()) return
    Row(modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy((-size * 0.25f))) {
        kinds.forEach { ServerBadge(it, size) }
    }
}
