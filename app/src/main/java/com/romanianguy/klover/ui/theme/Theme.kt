package com.romanianguy.klover.ui.theme

import android.app.UiModeManager
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.romanianguy.klover.data.prefs.Accent
import com.romanianguy.klover.data.prefs.AppSettings
import com.romanianguy.klover.data.prefs.MotionStyle
import com.romanianguy.klover.data.prefs.ThemeMode
import com.romanianguy.klover.ui.common.LocalAppSettings
import com.romanianguy.klover.ui.common.PressHighlight
import com.romanianguy.klover.ui.events.ProvideActiveEvent
import kotlinx.coroutines.delay

@Composable
fun isAppDark(settings: AppSettings): Boolean = when (settings.themeMode) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
}

// Tells Android which theme the app uses, so the next launch screen is drawn in it and not the system's. Android keeps the
// choice between runs. Only the signed-in profile's setting is trusted: before that the flow holds defaults
@Composable
fun RememberLaunchTheme(mode: ThemeMode, signedIn: Boolean) {
    val context = LocalContext.current
    LaunchedEffect(mode, signedIn) {
        if (!signedIn) return@LaunchedEffect
        // the profile's own settings may still be loading behind the defaults
        delay(LAUNCH_THEME_SETTLE_MS)
        val night = when (mode) {
            ThemeMode.System -> UiModeManager.MODE_NIGHT_AUTO
            ThemeMode.Light -> UiModeManager.MODE_NIGHT_NO
            ThemeMode.Dark -> UiModeManager.MODE_NIGHT_YES
        }
        context.getSystemService(UiModeManager::class.java)?.setApplicationNightMode(night)
    }
}

private const val LAUNCH_THEME_SETTLE_MS = 400L

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun KloverTheme(
    settings: AppSettings,
    content: @Composable () -> Unit,
) {
    val dark = isAppDark(settings)
    val context = LocalContext.current
    val seed = if (settings.accent == Accent.Custom) hueSeed(settings.accentHue) else settings.accent.seed
    val contrast = settings.contrast.level

    val colorScheme: ColorScheme = remember(seed, dark, settings.amoled, contrast, context) {
        val base = when {
            seed == null ->
                if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            else -> accentColorScheme(seed, dark, contrast)
        }
        if (dark && settings.amoled) base.asAmoled() else base
    }

    val shapes = remember(settings.cornerStyle) { scaledShapes(settings.cornerStyle.scale) }
    val typography = remember(settings.appFont) { kloverTypography(settings.appFont) }
    val density = LocalDensity.current
    val scaledDensity = remember(density, settings.textScale) { Density(density.density, density.fontScale * settings.textScale.factor) }

    CompositionLocalProvider(LocalAppSettings provides settings, LocalDensity provides scaledDensity) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            shapes = shapes,
            motionScheme = if (settings.motionStyle == MotionStyle.Bouncy) MotionScheme.expressive() else MotionScheme.standard(),
            typography = typography,
            content = {
                CompositionLocalProvider(LocalIndication provides PressHighlight) { ProvideActiveEvent(content) }
            },
        )
    }
}

private fun scaledShapes(scale: Float): Shapes = Shapes(
    extraSmall = RoundedCornerShape((4 * scale).dp),
    small = RoundedCornerShape((8 * scale).dp),
    medium = RoundedCornerShape((12 * scale).dp),
    large = RoundedCornerShape((16 * scale).dp),
    extraLarge = RoundedCornerShape((28 * scale).dp),
)
