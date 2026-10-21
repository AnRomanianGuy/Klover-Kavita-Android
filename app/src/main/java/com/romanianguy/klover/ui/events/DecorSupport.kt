package com.romanianguy.klover.ui.events

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.romanianguy.klover.ui.common.LocalAppSettings
import com.romanianguy.klover.ui.common.reducedMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// What the decor files share: the arrival animation, colours that follow light/dark, and a few shapes.

// arrives once when the screen opens, then stays
@Composable
internal fun rememberArrival(): Animatable<Float, androidx.compose.animation.core.AnimationVector1D> {
    val reduced = LocalAppSettings.current.reducedMotion()
    val arrive = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (arrive.value < 1f) arrive.animateTo(1f, tween(1500, easing = FastOutSlowInEasing))
    }
    return arrive
}

// overshoots 1 a little on the way, then settles at 1
internal fun overshoot(t: Float): Float {
    val c = 1.9f
    val x = t - 1f
    return 1f + (c + 1f) * x * x * x + c * x * x
}

internal class DecorColors(val wire: Color, val flake: Color) {
    companion object {
        // wire and flakes follow the app's light/dark so they show on both
        fun of(scheme: ColorScheme): DecorColors {
            val dark = scheme.surface.luminance() < 0.5f
            return DecorColors(
                wire = if (dark) lerp(Color(0xFF5BA676), scheme.tertiary, 0.1f) else lerp(Color(0xFF2C6B45), scheme.tertiary, 0.1f),
                flake = if (dark) Color.White.copy(alpha = 0.85f) else Color(0xFF6AA6DC),
            )
        }
    }
}

// a star with five points; [spin] turns it
internal fun DrawScope.drawStar(center: Offset, r: Float, color: Color, alpha: Float = 1f, spin: Float = 0f) {
    val path = Path()
    for (i in 0 until 10) {
        val angle = ((-90f + spin + i * 36f) * (PI / 180.0)).toFloat()
        val radius = if (i % 2 == 0) r else r * 0.45f
        val x = center.x + cos(angle) * radius
        val y = center.y + sin(angle) * radius
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color.copy(alpha = color.alpha * alpha))
}

// a sparkle: four points, with the sides drawn in towards the middle
internal fun DrawScope.drawSparkle(center: Offset, r: Float, color: Color, alpha: Float) {
    val path = Path().apply {
        moveTo(center.x, center.y - r)
        quadraticTo(center.x, center.y, center.x + r, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + r)
        quadraticTo(center.x, center.y, center.x - r, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - r)
        close()
    }
    drawPath(path, color.copy(alpha = color.alpha * alpha))
}

// same lump in other colours (St. Patrick's grass)
internal fun DrawScope.drawMound(centerX: Float, baseY: Float, width: Float, top: Color, bottom: Color) {
    val sink = density * 1.5f
    val h = width * 0.2f
    val lump = Brush.verticalGradient(listOf(top, bottom), startY = baseY - h * 1.6f, endY = baseY + sink)
    drawRoundRect(lump, Offset(centerX - width / 2, baseY - h), Size(width, h + sink), CornerRadius((h + sink) / 2))
    drawRoundRect(lump, Offset(centerX - width * 0.3f, baseY - h * 1.6f), Size(width * 0.5f, h * 1.2f), CornerRadius(h * 0.6f))
}
