package com.romanianguy.klover.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import com.romanianguy.klover.R
import com.romanianguy.klover.ui.common.KloverSlider
import com.romanianguy.klover.ui.common.rememberTouchHaptics
import kotlin.math.roundToInt

@Composable
internal fun rowColors() = ListItemDefaults.colors(containerColor = Color.Transparent)

@Composable
internal fun SettingsGroup(res: Int, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            text = stringResource(res),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp),
        )
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(vertical = 8.dp), content = content)
        }
    }
}

@Composable
internal fun ChoiceSetting(title: Int?, content: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (title != null) {
            Text(
                stringResource(title),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        content()
    }
}

@Composable
internal fun SwitchSetting(
    title: Int,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    hint: Int? = null,
    enabled: Boolean = true,
) {
    val haptics = rememberTouchHaptics()
    ListItem(
        modifier = Modifier.toggleable(
            checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = {
                haptics.toggle(it)
                onChange(it)
            },
        ),
        content = { Text(stringResource(title)) },
        supportingContent = hint?.let { { Text(stringResource(it)) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
        colors = rowColors(),
    )
}

// writes only when the finger lifts, so dragging stays smooth and does not hammer the disk
@Composable
internal fun SliderSetting(
    title: Int,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    key: Preferences.Key<Float>,
    vm: SettingsViewModel,
    format: (Float) -> String,
) {
    var dragging by remember(value) { mutableFloatStateOf(value) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(
            "${stringResource(title)} - ${format(dragging)}",
            style = MaterialTheme.typography.bodyLarge,
        )
        KloverSlider(
            value = dragging,
            onValueChange = { dragging = it },
            onValueChangeFinished = { vm.set(key, dragging) },
            valueRange = range,
        )
    }
}

@Composable
internal fun IntSliderSetting(
    title: Int,
    value: Int,
    range: IntRange,
    key: Preferences.Key<Int>,
    vm: SettingsViewModel,
) {
    var dragging by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(
            "${stringResource(title)} - ${stringResource(R.string.book_margin_value, dragging.roundToInt())}",
            style = MaterialTheme.typography.bodyLarge,
        )
        KloverSlider(
            value = dragging,
            onValueChange = { dragging = it },
            onValueChangeFinished = { vm.set(key, dragging.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
        )
    }
}
