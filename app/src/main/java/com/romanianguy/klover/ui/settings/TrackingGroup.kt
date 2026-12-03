package com.romanianguy.klover.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.romanianguy.klover.BuildConfig
import com.romanianguy.klover.R
import com.romanianguy.klover.data.tracking.SignIn
import com.romanianguy.klover.data.tracking.Tracker
import org.koin.compose.koinInject

// AniList sign-in and the one switch that goes with it; only built into the GitHub and Obtainium builds
@Composable
internal fun TrackingGroup() {
    val tracker = koinInject<Tracker>()
    val account by tracker.state.collectAsStateWithLifecycle()
    val signIn by tracker.signIn.collectAsStateWithLifecycle()
    val context = LocalContext.current
    SettingsGroup(R.string.tracking_group) {
        if (!account.connected) {
            ListItem(
                modifier = Modifier.clickable {
                    try {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, tracker.signInAddress(BuildConfig.ANILIST_CLIENT_ID, BuildConfig.ANILIST_AUTH).toUri()),
                        )
                    } catch (_: ActivityNotFoundException) {
                        // no browser on the phone: nothing to open
                    }
                },
                leadingContent = { Icon(Icons.Filled.Sync, contentDescription = null) },
                content = { Text(stringResource(R.string.tracking_connect)) },
                supportingContent = {
                    Text(
                        stringResource(
                            when (signIn) {
                                SignIn.Working -> R.string.tracking_sign_in_working
                                SignIn.Failed -> R.string.tracking_sign_in_failed
                                SignIn.Idle -> R.string.tracking_connect_hint
                            },
                        ),
                        color = if (signIn == SignIn.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                colors = rowColors(),
            )
        } else {
            ListItem(
                leadingContent = { Icon(Icons.Filled.Person, contentDescription = null) },
                overlineContent = { Text(stringResource(R.string.track_title)) },
                content = { Text(stringResource(R.string.tracking_signed_in, account.userName)) },
                colors = rowColors(),
            )
            SwitchSetting(
                title = R.string.tracking_auto_link,
                hint = R.string.tracking_auto_link_hint,
                checked = account.autoLink,
                onChange = tracker::setAutoLink,
            )
            ListItem(
                modifier = Modifier.clickable(onClick = tracker::signOut),
                leadingContent = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                content = { Text(stringResource(R.string.tracking_sign_out), color = MaterialTheme.colorScheme.error) },
                supportingContent = { Text(stringResource(R.string.tracking_sign_out_hint)) },
                colors = rowColors(),
            )
        }
    }
}
