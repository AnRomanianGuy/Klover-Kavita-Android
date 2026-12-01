package com.romanianguy.klover.ui.reader.book

import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import com.romanianguy.klover.R
import com.romanianguy.klover.data.prefs.AppSettings
import com.romanianguy.klover.data.prefs.BookTheme
import com.romanianguy.klover.data.prefs.PrefKeys
import com.romanianguy.klover.ui.common.KloverSlider

// the page colour choices, and the three colours of the custom one once it is picked
@Composable
fun BookThemeSection(
    prefs: AppSettings,
    onTheme: (BookTheme) -> Unit,
    onColor: (Preferences.Key<Int>, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = MaterialTheme.motionScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BookThemePicker(prefs, onSelect = onTheme)
        AnimatedVisibility(
            visible = prefs.bookTheme == BookTheme.Custom,
            enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
            exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
        ) {
            var open by rememberSaveable { mutableStateOf<String?>(null) }
            val rows = listOf(
                Triple(R.string.book_custom_background, PrefKeys.BOOK_CUSTOM_BACKGROUND, prefs.bookCustomBackground),
                Triple(R.string.book_custom_text, PrefKeys.BOOK_CUSTOM_TEXT, prefs.bookCustomText),
                Triple(R.string.book_custom_link, PrefKeys.BOOK_CUSTOM_LINK, prefs.bookCustomLink),
            )
            Column {
                for ((label, key, argb) in rows) {
                    ColorRow(
                        label = stringResource(label),
                        argb = argb,
                        expanded = open == key.name,
                        onToggle = { open = if (open == key.name) null else key.name },
                        onChange = { onColor(key, it) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorRow(label: String, argb: Int, expanded: Boolean, onToggle: () -> Unit, onChange: (Int) -> Unit) {
    // a drag shows in the swatch at once and is saved when the finger lifts
    val hsv = remember(argb) { FloatArray(3).also { AndroidColor.colorToHSV(argb, it) } }
    var hue by remember(argb) { mutableStateOf(hsv[0]) }
    var saturation by remember(argb) { mutableStateOf(hsv[1]) }
    var value by remember(argb) { mutableStateOf(hsv[2]) }
    val shown = Color(AndroidColor.HSVToColor(floatArrayOf(hue, saturation, value)))
    fun commit() = onChange(shown.toArgb())

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onToggle).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(shown)
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
            )
            Text(label, style = MaterialTheme.typography.bodyLarge)
        }
        val motion = MaterialTheme.motionScheme
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
            exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
        ) {
            Column {
                ColorSlider(stringResource(R.string.color_hue), hue, 0f..360f, { hue = it }, ::commit)
                ColorSlider(stringResource(R.string.color_saturation), saturation, 0f..1f, { saturation = it }, ::commit)
                ColorSlider(stringResource(R.string.color_brightness), value, 0f..1f, { value = it }, ::commit)
            }
        }
    }
}

@Composable
private fun ColorSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        KloverSlider(value = value, onValueChange = onChange, onValueChangeFinished = onDone, valueRange = range)
    }
}
