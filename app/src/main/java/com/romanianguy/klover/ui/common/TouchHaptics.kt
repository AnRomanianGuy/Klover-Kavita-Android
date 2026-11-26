package com.romanianguy.klover.ui.common

import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

@Stable
class TouchHaptics internal constructor(private val feedback: HapticFeedback, private val enabled: Boolean) {
    fun toggle(on: Boolean) = send(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)

    fun select() = send(HapticFeedbackType.SegmentTick)

    private fun send(type: HapticFeedbackType) {
        if (enabled) feedback.performHapticFeedback(type)
    }
}

@Composable
fun rememberTouchHaptics(): TouchHaptics {
    val feedback = LocalHapticFeedback.current
    val enabled = LocalAppSettings.current.haptics
    return remember(feedback, enabled) { TouchHaptics(feedback, enabled) }
}

@Composable
fun KloverSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val haptics = rememberTouchHaptics()
    Switch(
        checked = checked,
        onCheckedChange = {
            haptics.toggle(it)
            onCheckedChange(it)
        },
        modifier = modifier,
        enabled = enabled,
    )
}
