package com.romanianguy.klover.ui.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.CustomAccessibilityAction
import com.romanianguy.klover.R

// What a screen reader offers on a page of the reader. The taps at the edges and the swipes are gestures it cannot see, so
// turning the page and showing the controls are also actions in its menu
@Composable
internal fun pageActions(next: () -> Unit, previous: () -> Unit, controls: () -> Unit): List<CustomAccessibilityAction> {
    val resources = LocalResources.current
    val onNext = rememberUpdatedState(next)
    val onPrevious = rememberUpdatedState(previous)
    val onControls = rememberUpdatedState(controls)
    return remember(resources) {
        listOf(
            CustomAccessibilityAction(resources.getString(R.string.reader_action_next_page)) { onNext.value(); true },
            CustomAccessibilityAction(resources.getString(R.string.reader_action_previous_page)) { onPrevious.value(); true },
            CustomAccessibilityAction(resources.getString(R.string.reader_action_controls)) { onControls.value(); true },
        )
    }
}
