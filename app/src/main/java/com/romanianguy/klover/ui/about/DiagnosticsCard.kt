package com.romanianguy.klover.ui.about

import android.content.ClipData
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.romanianguy.klover.R
import com.romanianguy.klover.data.prefs.MotionStyle
import com.romanianguy.klover.ui.common.KloverSwitch
import com.romanianguy.klover.ui.common.LocalAppSettings
import com.romanianguy.klover.ui.common.PageSheet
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
    report?.let { ReportSheet(it, viewModel) }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ReportSheet(report: ReportUi, viewModel: AboutViewModel) {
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
    PageSheet(
        onDismissRequest = viewModel::closeReport,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ReportHeader(Modifier.rise(0))
            WarningCard(Modifier.rise(1))
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.rise(2),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.about_report_server), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(R.string.about_report_server_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    KloverSwitch(checked = report.includeServer, onCheckedChange = { viewModel.openReport(it) })
                }
            }
            ReportText(text, report.refreshing, Modifier.rise(3))
            // the buttons come up to full strength as the report arrives
            val ready by animateFloatAsState(if (text != null) 1f else 0.45f, tween(300), label = "report-buttons")
            FlowRow(
                modifier = Modifier.rise(4).graphicsLayer { alpha = ready },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    enabled = text != null,
                    onClick = {
                        copy()
                        val issue = Intent(Intent.ACTION_VIEW, NEW_ISSUE_URL.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { context.startActivity(issue) }
                    },
                ) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.about_report_issue))
                }
                FilledTonalButton(enabled = text != null, onClick = { copy() }) {
                    Icon(
                        if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(if (copied) R.string.about_report_copied else R.string.about_report_copy))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Badge(icon: androidx.compose.ui.graphics.vector.ImageVector, container: Color, content: Color, size: Int = 48) {
    Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(size.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(container))
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size((size / 2).dp))
    }
}

@Composable
private fun ReportHeader(modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Badge(Icons.Outlined.BugReport, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, size = 56)
        Column {
            Text(stringResource(R.string.about_report_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.about_report_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun WarningCard(modifier: Modifier = Modifier) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.errorContainer, modifier = modifier) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
            Badge(Icons.Outlined.Warning, MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError, size = 40)
            Text(
                stringResource(R.string.about_report_notice),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

// each piece of the sheet rises into place a moment after the one above it
@Composable
private fun Modifier.rise(index: Int): Modifier {
    val reduced = LocalAppSettings.current.motionStyle == MotionStyle.Reduced
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (reduced) 120 else 420,
            delayMillis = if (reduced) 0 else 60 + index * 60,
            easing = FastOutSlowInEasing,
        ),
        label = "report-rise",
    )
    return graphicsLayer {
        alpha = progress
        if (!reduced) translationY = (1f - progress) * 20.dp.toPx()
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ReportText(text: String?, refreshing: Boolean, modifier: Modifier = Modifier) {
    val motion = LocalAppSettings.current.motionStyle
    val sizeSpec: FiniteAnimationSpec<IntSize> = when (motion) {
        MotionStyle.Reduced -> snap()
        MotionStyle.Bouncy -> spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
        MotionStyle.Calm -> spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
    }
    // while a new report replaces the one on screen, the old one stays and dims a little
    val dim by animateFloatAsState(if (refreshing) 0.45f else 1f, tween(200), label = "report-dim")
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier.fillMaxWidth(),
    ) {
        AnimatedContent(
            targetState = text,
            modifier = Modifier.graphicsLayer { alpha = dim },
            transitionSpec = {
                if (motion == MotionStyle.Reduced) {
                    fadeIn(tween(120)) togetherWith fadeOut(tween(80)) using SizeTransform(clip = true) { _, _ -> snap() }
                } else {
                    val enter = fadeIn(tween(320, delayMillis = 120)) +
                        slideInVertically(tween(420, delayMillis = 120, easing = FastOutSlowInEasing)) { it / 16 }
                    enter togetherWith fadeOut(tween(160)) using SizeTransform(clip = true) { _, _ -> sizeSpec }
                }
            },
            label = "report-text",
        ) { shown ->
            if (shown == null) {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LoadingIndicator()
                    Text(
                        stringResource(R.string.about_report_working),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                SelectionContainer {
                    Text(
                        shown,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier
                            .heightIn(max = 280.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                    )
                }
            }
        }
    }
}
