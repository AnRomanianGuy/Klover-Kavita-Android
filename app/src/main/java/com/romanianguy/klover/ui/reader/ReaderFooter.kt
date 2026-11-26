package com.romanianguy.klover.ui.reader

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.datastore.preferences.core.Preferences
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.romanianguy.klover.R
import com.romanianguy.klover.data.prefs.AppSettings
import com.romanianguy.klover.data.prefs.InfoBar
import com.romanianguy.klover.data.prefs.InfoBarKind
import com.romanianguy.klover.data.prefs.infoBar
import com.romanianguy.klover.data.prefs.infoBarKey
import java.util.Date
import kotlin.math.roundToInt

private const val FOOTER_ALPHA = 0.6f
private const val PILL_ALPHA = 0.85f
private const val FROST_BLUR = 40f
private const val FROST_TINT = 0.4f

// for pages that fill the screen (comics, PDF, webtoon): what is switched on as small light text on a frosted patch over the
// bottom edge. Nothing of the page is given up, and the caller hides it while the page is zoomed or moving
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FooterPill(
    bar: InfoBar,
    title: String,
    page: String,
    progress: Float,
    // the page behind, blurred under the text so it stays readable on any art
    backdrop: GraphicsLayer,
    modifier: Modifier = Modifier,
) {
    val battery = if (bar.battery) "${rememberBatteryPercent()}%" else null
    val clock = if (bar.clock) rememberClock() else null
    val text = listOfNotNull(
        title.takeIf { bar.title && it.isNotBlank() },
        page.takeIf { it.isNotBlank() },
        "${(progress * 100).roundToInt().coerceIn(0, 100)}%".takeIf { bar.progress },
        battery,
        clock,
    ).joinToString("  ·  ")
    val bars = WindowInsets.systemBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    Box(modifier.fillMaxWidth()) {
        if (text.isNotEmpty()) {
            val blurred = rememberGraphicsLayer()
            var origin by remember { mutableStateOf(Offset.Zero) }
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = bars + 6.dp, start = 24.dp, end = 24.dp)
                    .onGloballyPositioned { origin = it.positionInRoot() }
                    .clip(RoundedCornerShape(10.dp))
                    .drawBehind {
                        blurred.renderEffect = BlurEffect(FROST_BLUR, FROST_BLUR, TileMode.Clamp)
                        blurred.record { translate(-origin.x, -origin.y) { drawLayer(backdrop) } }
                        drawLayer(blurred)
                        drawRect(Color.Black.copy(alpha = FROST_TINT))
                    },
            ) {
                Text(
                    text,
                    Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    color = Color.White.copy(alpha = PILL_ALPHA),
                    style = MaterialTheme.typography.labelSmall.copy(shadow = Shadow(Color.Black, blurRadius = 6f)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// a quiet line under the text: the book on the left, the page in the middle, how far along, the battery and the time on the right
@Composable
internal fun ReaderFooter(
    bar: InfoBar,
    title: String,
    // where the reader is in the book, shown in the middle; blank for none
    page: String,
    // held like a book the middle is the fold, so the page goes beside the other figures on the right page instead
    atFold: Boolean,
    progress: Float,
    color: Color,
    sidePadDp: Int,
    modifier: Modifier = Modifier,
) {
    val tint = color.copy(alpha = FOOTER_ALPHA)
    val style = MaterialTheme.typography.labelSmall
    Row(modifier.fillMaxWidth().padding(horizontal = sidePadDp.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            if (bar.title) Text(title, color = tint, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!atFold) Text(page, color = tint, style = style, maxLines = 1)
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
            if (atFold) Text(page, color = tint, style = style, maxLines = 1)
            if (bar.progress) Text("${(progress * 100).roundToInt().coerceIn(0, 100)}%", color = tint, style = style)
            if (bar.battery) Text("${rememberBatteryPercent()}%", color = tint, style = style)
            if (bar.clock) Text(rememberClock(), color = tint, style = style)
        }
    }
}

// the four things an info bar can show, as chips; each kind of reader keeps its own
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InfoBarChips(
    kind: InfoBarKind,
    settings: AppSettings,
    onSet: (Preferences.Key<Int>, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bar = settings.infoBar(kind)
    val parts = listOf(
        Triple(R.string.reader_footer_title, bar.title) { on: Boolean -> bar.copy(title = on) },
        Triple(R.string.reader_footer_progress, bar.progress) { on: Boolean -> bar.copy(progress = on) },
        Triple(R.string.reader_footer_battery, bar.battery) { on: Boolean -> bar.copy(battery = on) },
        Triple(R.string.reader_footer_clock, bar.clock) { on: Boolean -> bar.copy(clock = on) },
    )
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((label, on, change) in parts) {
            FilterChip(
                selected = on,
                onClick = { onSet(infoBarKey(kind), change(!on).toMask()) },
                label = { Text(stringResource(label)) },
                leadingIcon = if (on) {
                    { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun rememberClock(): String {
    val context = LocalContext.current
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                now = System.currentTimeMillis()
            }
        }
        // the system ticks once a minute; the zone and the 12/24 hour choice can change too
        val filter = IntentFilter(Intent.ACTION_TIME_TICK).apply {
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
        }
        context.registerReceiver(receiver, filter)
        now = System.currentTimeMillis()
        onDispose { context.unregisterReceiver(receiver) }
    }
    return DateFormat.getTimeFormat(context).format(Date(now))
}

@Composable
private fun rememberBatteryPercent(): Int {
    val context = LocalContext.current
    val sticky = remember(context) { context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }
    var percent by remember { mutableIntStateOf(batteryPercent(sticky)) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                percent = batteryPercent(intent)
            }
        }
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        onDispose { context.unregisterReceiver(receiver) }
    }
    return percent
}

private fun batteryPercent(intent: Intent?): Int {
    val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    return if (level >= 0 && scale > 0) level * 100 / scale else 0
}
