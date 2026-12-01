package com.romanianguy.klover.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import kotlin.math.min

// Text in a bar of fixed width (the navigation labels) grows with the system text size, but only up to [limit] times: past
// that the labels no longer fit the bar and are cut off. The rest of the app follows the text size without a limit
@Composable
internal fun WithFontScaleCap(limit: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, min(density.fontScale, limit)), content = content)
}

// the labels of the navigation bars
internal const val NAV_LABEL_FONT_SCALE = 1.35f
