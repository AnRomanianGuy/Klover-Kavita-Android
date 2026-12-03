package com.romanianguy.klover.ui.settings

import android.content.Intent
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.romanianguy.klover.BuildConfig
import com.romanianguy.klover.R
import com.romanianguy.klover.data.prefs.PrefKeys
import com.romanianguy.klover.ui.common.ConnectedChoiceGroup
import com.romanianguy.klover.ui.common.rememberNotificationAsker
import com.romanianguy.klover.ui.common.reveal
import com.romanianguy.klover.ui.profiles.ProfileSettingsSection
import java.time.LocalDate

@Composable
internal fun AccountTab(state: SettingsUiState, vm: SettingsViewModel) {
    var confirmSignOut by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmImport by remember { mutableStateOf(false) }
    val backupResult by vm.backupResult.collectAsStateWithLifecycle()
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportTo(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importFrom(uri)
    }

    AccountGroup(state, vm, onSignOut = { confirmSignOut = true })
    SettingsGroup(R.string.settings_data_group, Modifier.reveal(1)) {
        SwitchSetting(
            title = R.string.settings_data_saver,
            hint = R.string.settings_data_saver_hint,
            checked = state.settings.dataSaver,
            onChange = { vm.set(PrefKeys.DATA_SAVER, it) },
        )
    }
    DownloadsGroup(state, vm)
    NotificationsGroup(state, vm)
    if (BuildConfig.TRACKING) TrackingGroup()
    StorageGroup(vm)
    BackupGroup(
        onExport = { exportLauncher.launch("klover-backup-${LocalDate.now()}.json") },
        onImport = { confirmImport = true },
    )
    AboutGroup(onReset = { confirmReset = true })

    if (confirmSignOut) {
        ConfirmDialog(
            title = R.string.settings_sign_out_title,
            body = R.string.settings_sign_out_body,
            confirm = R.string.settings_sign_out,
            onDismiss = { confirmSignOut = false },
            onConfirm = vm::signOut,
        )
    }
    if (confirmImport) {
        ConfirmDialog(
            title = R.string.settings_backup_import_title,
            body = R.string.settings_backup_import_body,
            confirm = R.string.settings_backup_import_choose,
            onDismiss = { confirmImport = false },
            onConfirm = { importLauncher.launch(arrayOf("*/*")) },
        )
    }
    backupResult?.let { message ->
        AlertDialog(
            onDismissRequest = vm::dismissBackupResult,
            text = { Text(stringResource(message)) },
            confirmButton = { TextButton(onClick = vm::dismissBackupResult) { Text(stringResource(R.string.backup_done)) } },
        )
    }
    if (confirmReset) {
        ConfirmDialog(
            title = R.string.settings_reset_title,
            body = R.string.settings_reset_body,
            confirm = R.string.settings_reset_confirm,
            onDismiss = { confirmReset = false },
            onConfirm = vm::resetAll,
        )
    }
}

@Composable
private fun ConfirmDialog(title: Int, body: Int, confirm: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(body)) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text(stringResource(confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun AccountGroup(state: SettingsUiState, vm: SettingsViewModel, onSignOut: () -> Unit) {
    SettingsGroup(R.string.settings_account, Modifier.reveal(0)) {
        ProfileSettingsSection()
        state.session?.let { session ->
            ListItem(
                leadingContent = { Icon(Icons.Filled.Dns, contentDescription = null) },
                overlineContent = { Text(stringResource(R.string.settings_server)) },
                content = { Text(session.serverUrl) },
                colors = rowColors(),
            )
            if (session.username.isNotBlank()) {
                ListItem(
                    leadingContent = { Icon(Icons.Filled.Person, contentDescription = null) },
                    overlineContent = { Text(stringResource(R.string.settings_signed_in_as)) },
                    content = { Text(session.username) },
                    colors = rowColors(),
                )
            }
        }
        ListItem(
            modifier = Modifier.clickable(onClick = onSignOut),
            leadingContent = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            content = { Text(stringResource(R.string.settings_sign_out), color = MaterialTheme.colorScheme.error) },
            colors = rowColors(),
        )

        SwitchSetting(
            title = R.string.settings_queue_marks,
            hint = R.string.settings_queue_marks_hint,
            checked = state.settings.queueMarks,
            onChange = { vm.set(PrefKeys.QUEUE_MARKS, it) },
        )
        SwitchSetting(
            title = R.string.settings_garden,
            hint = R.string.settings_garden_hint,
            checked = state.settings.garden,
            onChange = { vm.set(PrefKeys.GARDEN, it) },
        )
        if (state.settings.garden) {
            ChoiceSetting(R.string.settings_weekly_goal) {
                ConnectedChoiceGroup(
                    listOf(0, 60, 120, 300),
                    state.settings.weeklyGoalMinutes,
                    { vm.set(PrefKeys.WEEKLY_GOAL, it) },
                ) {
                    Text(if (it == 0) stringResource(R.string.settings_goal_off) else stringResource(R.string.settings_goal_minutes, it))
                }
            }
        }
        SwitchSetting(
            title = R.string.settings_incognito,
            hint = R.string.settings_incognito_hint,
            checked = state.settings.incognito,
            onChange = { vm.set(PrefKeys.INCOGNITO, it) },
        )
    }
}

@Composable
private fun DownloadsGroup(state: SettingsUiState, vm: SettingsViewModel) {
    SettingsGroup(R.string.settings_downloads, Modifier.reveal(2)) {
        SwitchSetting(
            title = R.string.settings_download_wifi,
            hint = R.string.settings_download_wifi_hint,
            checked = state.settings.downloadWifiOnly,
            onChange = { vm.set(PrefKeys.DOWNLOAD_WIFI_ONLY, it) },
        )
        ChoiceSetting(R.string.settings_download_parallel) {
            ConnectedChoiceGroup(
                listOf(1, 2, 3),
                state.settings.downloadParallel,
                { vm.set(PrefKeys.DOWNLOAD_PARALLEL, it) },
            ) {
                Text("$it")
            }
        }
        SwitchSetting(
            title = R.string.settings_auto_delete,
            hint = R.string.settings_auto_delete_hint,
            checked = state.settings.autoDeleteRead,
            onChange = { vm.set(PrefKeys.AUTO_DELETE_READ, it) },
        )

        SwitchSetting(
            title = R.string.settings_smart_downloads,
            hint = R.string.settings_smart_downloads_hint,
            checked = state.settings.smartDownloads,
            onChange = { vm.set(PrefKeys.SMART_DOWNLOADS, it) },
        )
        AnimatedVisibility(visible = state.settings.smartDownloads) {
            Column {
                ChoiceSetting(R.string.settings_smart_ahead) {
                    ConnectedChoiceGroup(
                        listOf(1, 2, 3, 5),
                        state.settings.smartAhead,
                        { vm.set(PrefKeys.SMART_AHEAD, it) },
                    ) {
                        Text("$it")
                    }
                }
                SwitchSetting(
                    title = R.string.settings_smart_cleanup,
                    hint = R.string.settings_smart_cleanup_hint,
                    checked = state.settings.smartCleanup,
                    onChange = { vm.set(PrefKeys.SMART_CLEANUP, it) },
                )
            }
        }
    }
}

@Composable
private fun NotificationsGroup(state: SettingsUiState, vm: SettingsViewModel) {
    val context = LocalContext.current
    val askPermission = rememberNotificationAsker()
    var allowed by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    // coming back from the permission dialog or the system settings
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) allowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    SettingsGroup(R.string.settings_notifications, Modifier.reveal(2)) {
        SwitchSetting(
            title = R.string.settings_notify_new_chapters,
            hint = R.string.settings_notify_new_chapters_hint,
            checked = state.settings.notifyNewChapters,
            onChange = {
                if (it) askPermission()
                vm.set(PrefKeys.NOTIFY_NEW_CHAPTERS, it)
            },
        )
        SwitchSetting(
            title = R.string.settings_notify_downloads,
            hint = R.string.settings_notify_downloads_hint,
            checked = state.settings.notifyDownloads,
            onChange = {
                if (it) askPermission()
                vm.set(PrefKeys.NOTIFY_DOWNLOADS, it)
            },
        )
        if (!allowed && (state.settings.notifyNewChapters || state.settings.notifyDownloads)) {
            ListItem(
                modifier = Modifier.clickable {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                },
                leadingContent = {
                    Icon(Icons.Filled.NotificationsOff, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                },
                overlineContent = { Text(stringResource(R.string.settings_notify_blocked)) },
                content = { Text(stringResource(R.string.settings_notify_blocked_hint)) },
                colors = rowColors(),
            )
        }
    }
}

@Composable
private fun StorageGroup(vm: SettingsViewModel) {
    SettingsGroup(R.string.settings_storage, Modifier.reveal(2)) {
        val cacheBytes by vm.cacheBytes.collectAsStateWithLifecycle()
        val context = LocalContext.current
        ListItem(
            content = { Text(stringResource(R.string.settings_storage_cache)) },
            supportingContent = { Text(Formatter.formatShortFileSize(context, cacheBytes)) },
            trailingContent = {
                OutlinedButton(onClick = vm::clearCache, enabled = cacheBytes > 0) { Text(stringResource(R.string.settings_storage_clear)) }
            },
            colors = rowColors(),
        )
    }
}

@Composable
private fun BackupGroup(onExport: () -> Unit, onImport: () -> Unit) {
    SettingsGroup(R.string.settings_backup, Modifier.reveal(3)) {
        ListItem(
            modifier = Modifier.clickable(onClick = onExport),
            leadingContent = { Icon(Icons.Filled.Upload, contentDescription = null) },
            content = { Text(stringResource(R.string.settings_backup_export)) },
            supportingContent = { Text(stringResource(R.string.settings_backup_export_hint)) },
            colors = rowColors(),
        )
        ListItem(
            modifier = Modifier.clickable(onClick = onImport),
            leadingContent = { Icon(Icons.Filled.Download, contentDescription = null) },
            content = { Text(stringResource(R.string.settings_backup_import)) },
            supportingContent = { Text(stringResource(R.string.settings_backup_import_hint)) },
            colors = rowColors(),
        )
    }
}

@Composable
private fun AboutGroup(onReset: () -> Unit) {
    SettingsGroup(R.string.settings_about, Modifier.reveal(4)) {
        ListItem(
            content = { Text(stringResource(R.string.app_name)) },
            supportingContent = { Text(stringResource(R.string.settings_version, BuildConfig.VERSION_NAME)) },
            colors = rowColors(),
        )
        OutlinedButton(
            onClick = onReset,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        ) { Text(stringResource(R.string.settings_reset)) }
    }
}
