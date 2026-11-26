package com.romanianguy.klover.ui.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.romanianguy.klover.R
import com.romanianguy.klover.data.garden.YearRecap
import com.romanianguy.klover.ui.common.KloverSwitch
import com.romanianguy.klover.ui.common.LocalAppSettings
import com.romanianguy.klover.ui.common.PageSheet
import com.romanianguy.klover.ui.common.shareImage
import kotlinx.coroutines.launch

@Composable
fun YearRecapEntry(recap: YearRecap, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Row(
            Modifier.padding(20.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.CalendarMonth, contentDescription = null)
            Column {
                Text(stringResource(R.string.year_entry_title, recap.year), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.year_entry_body), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YearRecapSheet(recap: YearRecap, onDismiss: () -> Unit) {
    var showSeries by rememberSaveable { mutableStateOf(true) }
    val layer = rememberGraphicsLayer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val garden = LocalAppSettings.current.garden
    val text = stringResource(R.string.year_share_text, recap.year)
    val chooser = stringResource(R.string.year_share_title)
    PageSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)) {
                YearRecapCard(
                    recap,
                    showSeries = showSeries,
                    showClovers = garden,
                    modifier = Modifier.drawWithContent {
                        layer.record { this@drawWithContent.drawContent() }
                        drawLayer(layer)
                    },
                )
            }
            if (recap.topSeries.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.year_show_series), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    KloverSwitch(checked = showSeries, onCheckedChange = { showSeries = it })
                }
            }
            Button(
                onClick = { scope.launch { shareImage(context, layer.toImageBitmap(), "klover-${recap.year}.png", text, chooser) } },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Share, contentDescription = null)
                Text(stringResource(R.string.year_share), Modifier.padding(start = 8.dp))
            }
        }
    }
}
