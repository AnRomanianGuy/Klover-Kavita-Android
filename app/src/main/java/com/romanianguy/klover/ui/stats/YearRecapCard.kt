package com.romanianguy.klover.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.romanianguy.klover.R
import com.romanianguy.klover.data.garden.YearRecap
import com.romanianguy.klover.data.stats.durationParts
import com.romanianguy.klover.ui.garden.drawCloverLeaves
import java.time.format.TextStyle

// the picture that gets shared: square corners, so the saved image has no transparent edges
@Composable
fun YearRecapCard(recap: YearRecap, showSeries: Boolean, showClovers: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val ink = scheme.onPrimaryContainer
    val locale = LocalConfiguration.current.locales[0]
    Column(
        modifier
            .fillMaxWidth()
            .background(Brush.linearGradient(listOf(scheme.primaryContainer, lerp(scheme.primaryContainer, scheme.surface, 0.5f))))
            .drawBehind {
                val side = size.width * 0.8f
                val left = size.width * 0.35f
                val top = -size.width * 0.12f
                inset(left, top, size.width - left - side, size.height - top - side) {
                    drawCloverLeaves(4, ink.copy(alpha = 0.07f), Color.Transparent, veins = false)
                }
            }
            .padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(
            stringResource(R.string.year_card_title, recap.year),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = ink,
        )
        Hero(recap.seconds, ink)
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                StatBlock(
                    recap.activeDays.toString(),
                    pluralStringResource(R.plurals.year_days_label, recap.activeDays),
                    Modifier.weight(1f),
                )
                StatBlock(
                    recap.chapters.toString(),
                    pluralStringResource(R.plurals.year_chapters_label, recap.chapters),
                    Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                StatBlock(
                    recap.pages.toString(),
                    pluralStringResource(R.plurals.year_pages_label, recap.pages),
                    Modifier.weight(1f),
                )
                StatBlock(
                    recap.longestStreak.toString(),
                    stringResource(R.string.year_streak_label),
                    Modifier.weight(1f),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            recap.busiestMonth?.let {
                val name = it.getDisplayName(TextStyle.FULL_STANDALONE, locale)
                Text(stringResource(R.string.year_busiest_month, name), style = MaterialTheme.typography.bodyLarge, color = ink)
            }
            if (recap.bestDaySeconds >= 60) {
                Text(
                    stringResource(R.string.year_longest_day, formatDuration(recap.bestDaySeconds)),
                    style = MaterialTheme.typography.bodyLarge,
                    color = ink,
                )
            }
        }
        if (showSeries && recap.topSeries.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(R.string.year_top_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = ink.copy(alpha = 0.75f),
                )
                recap.topSeries.forEachIndexed { index, series ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${index + 1}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ink)
                        Text(
                            series.name,
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            color = ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val unit = pluralStringResource(R.plurals.year_chapters_label, series.chapters)
                        Text(
                            "${series.chapters} $unit",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ink.copy(alpha = 0.75f),
                        )
                    }
                }
            }
        }
        if (showClovers && recap.clovers > 0) Clovers(recap)
        Text(
            stringResource(R.string.year_footer),
            style = MaterialTheme.typography.labelMedium,
            color = ink.copy(alpha = 0.7f),
        )
    }
}

@Composable
private fun Hero(seconds: Long, ink: Color) {
    val (hours, minutes) = durationParts(seconds)
    val inHours = hours > 0
    val number = if (inHours) hours else minutes
    Column {
        Text(number.toString(), style = MaterialTheme.typography.displayLarge, fontSize = 76.sp, fontWeight = FontWeight.Bold, color = ink)
        Text(
            if (inHours) pluralStringResource(R.plurals.year_hours, number) else pluralStringResource(R.plurals.year_minutes, number),
            style = MaterialTheme.typography.titleMedium,
            color = ink,
        )
    }
}

@Composable
private fun StatBlock(value: String, label: String, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onPrimaryContainer
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = ink)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = ink.copy(alpha = 0.8f))
    }
}

@Composable
private fun Clovers(recap: YearRecap) {
    val scheme = MaterialTheme.colorScheme
    val leaves = when {
        recap.fiveLeaf > 0 -> 5
        recap.fourLeaf > 0 -> 4
        else -> 3
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(34.dp)) { drawCloverLeaves(leaves, scheme.primary, scheme.primaryContainer) }
        Column {
            Text(
                pluralStringResource(R.plurals.year_clovers, recap.clovers, recap.clovers),
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onPrimaryContainer,
            )
            if (recap.fourLeaf + recap.fiveLeaf > 0) {
                Text(
                    stringResource(R.string.year_clovers_rare, recap.fourLeaf, recap.fiveLeaf),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
            }
        }
    }
}
