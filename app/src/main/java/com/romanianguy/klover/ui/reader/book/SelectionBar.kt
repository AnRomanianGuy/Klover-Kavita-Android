package com.romanianguy.klover.ui.reader.book

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.romanianguy.klover.R

// what can be done with the text the reader picked: copy it, look it up, share it, hear it, or pick more round it
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SelectionBar(
    text: String,
    onWider: () -> Unit,
    onListen: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val bottom = WindowInsets.systemBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    Surface(
        modifier = modifier.padding(bottom = bottom + 12.dp, start = 16.dp, end = 16.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
    ) {
        FlowRow(
            Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(0.dp, Alignment.CenterHorizontally),
        ) {
            TextButton(onClick = {
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                clipboard.setPrimaryClip(ClipData.newPlainText(null, text))
                // Android 13 and up shows its own note that the text was copied
                onClose()
            }) { Text(stringResource(R.string.select_copy)) }
            TextButton(onClick = {
                lookUp(context, text)
                onClose()
            }) { Text(stringResource(R.string.select_look_up)) }
            TextButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                onClose()
            }) { Text(stringResource(R.string.select_share)) }
            TextButton(onClick = onListen) { Text(stringResource(R.string.select_listen)) }
            TextButton(onClick = onWider) { Text(stringResource(R.string.select_more)) }
        }
    }
}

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
