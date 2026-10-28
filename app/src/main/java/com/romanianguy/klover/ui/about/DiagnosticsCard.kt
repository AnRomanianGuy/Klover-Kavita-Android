package com.romanianguy.klover.ui.about

import android.content.ClipData
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.romanianguy.klover.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

private const val NEW_ISSUE_URL = "$REPO_URL/issues/new?template=bug_report.md"

@Composable
internal fun DiagnosticsCard(viewModel: AboutViewModel = koinViewModel()) {
    val report by viewModel.report.collectAsStateWithLifecycle()
    InfoCard(R.string.about_section_diagnostics) {
        Text(stringResource(R.string.about_diagnostics_body), style = MaterialTheme.typography.bodyMedium)
        Button(onClick = { viewModel.openReport() }) { Text(stringResource(R.string.about_diagnostics_button)) }
    }
    report?.let { ReportDialog(it, viewModel) }
}

@Composable
private fun ReportDialog(report: ReportUi, viewModel: AboutViewModel) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2000)
            copied = false
        }
    }
    val text = report.text
    fun copy() = scope.launch {
        if (text != null) clipboard.setClipEntry(ClipData.newPlainText("Klover report", text).toClipEntry())
        copied = true
    }
    AlertDialog(
        onDismissRequest = viewModel::closeReport,
        title = { Text(stringResource(R.string.about_report_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.errorContainer) {
                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Outlined.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        Text(
                            stringResource(R.string.about_report_notice),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.about_report_server), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(R.string.about_report_server_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = report.includeServer, onCheckedChange = { viewModel.openReport(it) })
                }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp),
                ) {
                    if (text == null) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.about_report_working), style = MaterialTheme.typography.bodyMedium)
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                    } else {
                        SelectionContainer {
                            Text(
                                text,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                modifier = Modifier.verticalScroll(rememberScrollState()).padding(12.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(enabled = text != null, onClick = { copy() }) {
                    Text(stringResource(if (copied) R.string.about_report_copied else R.string.about_report_copy))
                }
                TextButton(
                    enabled = text != null,
                    onClick = {
                        copy()
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, NEW_ISSUE_URL.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    },
                ) { Text(stringResource(R.string.about_report_issue)) }
            }
        },
        dismissButton = { TextButton(onClick = viewModel::closeReport) { Text(stringResource(R.string.about_report_close)) } },
    )
}
