package com.romanianguy.klover.ui.reader.book

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.romanianguy.klover.R
import com.romanianguy.klover.data.prefs.MotionStyle
import com.romanianguy.klover.ui.common.LocalAppSettings
import kotlinx.coroutines.delay

// what can be done with the text the reader picked: copy it, look it up, share it, hear it, or pick more round it
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SelectionBar(
    visible: Boolean,
    text: String,
    onWider: () -> Unit,
    onListen: () -> Unit,
    onHighlight: (Int) -> Unit,
    onNote: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val motion = LocalAppSettings.current.motionStyle
    // Highlight swaps the buttons for the colours to mark in
    var choosing by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        // after the bar has finished closing, so it does not flash back to its buttons on the way out
        if (!visible) delay(400)
        choosing = false
    }
    val bottom = WindowInsets.systemBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    AnimatedVisibility(
        visible = visible,
        modifier = modifier.padding(bottom = bottom + 12.dp, start = 16.dp, end = 16.dp),
        enter = popIn(motion),
        exit = popOut(motion),
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 3.dp,
            // an outline and not a shadow, which the pop-in animation would clip to a box
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            if (choosing) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ColourDots(selected = -1, onPick = onHighlight)
                    TextButton(onClick = onNote) { Text(stringResource(R.string.select_note)) }
                }
                return@Surface
            }
            FlowRow(
                Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(0.dp, Alignment.CenterHorizontally),
            ) {
                TextButton(onClick = {
                    copyText(context, text)
                    onClose()
                }) { Text(stringResource(R.string.select_copy)) }
                TextButton(onClick = {
                    lookUp(context, text)
                    onClose()
                }) { Text(stringResource(R.string.select_look_up)) }
                TextButton(onClick = {
                    shareText(context, text)
                    onClose()
                }) { Text(stringResource(R.string.select_share)) }
                TextButton(onClick = onListen) { Text(stringResource(R.string.select_listen)) }
                TextButton(onClick = { choosing = true }) { Text(stringResource(R.string.select_highlight)) }
                TextButton(onClick = onWider) { Text(stringResource(R.string.select_more)) }
            }
        }
    }
}

// the pop-up swells up from the bottom edge like the cards do when held: a bounce, a calm settle, or a plain fade
internal fun popIn(motion: MotionStyle): EnterTransition = when (motion) {
    MotionStyle.Bouncy -> scaleIn(spring(dampingRatio = 0.5f, stiffness = 360f), initialScale = 0.7f, transformOrigin = BOTTOM) +
        slideInVertically(spring(dampingRatio = 0.6f, stiffness = 360f)) { it / 2 } + fadeIn(tween(120))
    MotionStyle.Calm -> scaleIn(spring(dampingRatio = 1f, stiffness = 320f), initialScale = 0.92f, transformOrigin = BOTTOM) +
        fadeIn(tween(160))
    MotionStyle.Reduced -> fadeIn(tween(120))
}

internal fun popOut(motion: MotionStyle): ExitTransition = when (motion) {
    MotionStyle.Reduced -> fadeOut(tween(100))
    else -> scaleOut(tween(140), targetScale = 0.9f, transformOrigin = BOTTOM) + fadeOut(tween(140))
}

private val BOTTOM = TransformOrigin(0.5f, 1f)

// the system's own text actions, so any dictionary or translate app on the phone can answer
private fun lookUp(context: Context, text: String) {
    val process = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
        .putExtra(Intent.EXTRA_PROCESS_TEXT, text).putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
    val search = Intent(Intent.ACTION_WEB_SEARCH).putExtra("query", text)
    val chosen = Intent.createChooser(process, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(chosen) }.recoverCatching {
        context.startActivity(search.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { Toast.makeText(context, R.string.select_no_app, Toast.LENGTH_SHORT).show() }
}

internal fun copyText(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard.setPrimaryClip(ClipData.newPlainText(null, text))
    // Android 13 and up shows its own note that the text was copied
}

internal fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
