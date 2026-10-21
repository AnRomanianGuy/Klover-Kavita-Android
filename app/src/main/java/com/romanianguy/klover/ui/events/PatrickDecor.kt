package com.romanianguy.klover.ui.events

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.romanianguy.klover.R
import kotlin.math.roundToInt

private val Clover = Color(0xFF2FA35B)
private val CloverDark = Color(0xFF17703D)
private val CloverLight = Color(0xFF6BD08A)
private val Coin = Color(0xFFFFC94D)
private val CoinDark = Color(0xFFD99A1E)
private val Orange = Color(0xFFFF8A3D)
private val Iron = Color(0xFF454B58)
private val HatGreen = Color(0xFF1F8A4C)
private val HatDark = Color(0xFF14663A)
private val RainbowBands = listOf(
    Color(0xFFE5484D), Color(0xFFF5A524), Color(0xFFFFD84D), Color(0xFF3FBF6F), Color(0xFF4DA3FF), Color(0xFF8E6BE8),
)
private val BuntingColors = listOf(Clover, Color.White, Orange, CloverLight)

internal val PatrickLook = EventLook(
    name = R.string.profile_seasonal_st_patricks,
    ring = listOf(Clover, Coin, Clover, CloverLight, Clover),
    badge = { corner, width -> drawShamrock(corner, width * 0.36f, Clover, 1f, 4, 8f) },
    perch = { drawPatrickPerch() },
    decor = { bottomInset, startX, perched, modifier -> PatrickDecor(bottomInset, startX, perched, modifier) },
    pageDecor = { modifier -> PatrickPageDecor(modifier) },
)

// St. Patrick's Day decor, drawn over the app and never in the way of a touch: green, white and orange bunting
// along the top (inside the status bar band, hung around a camera hole) with clovers and coins under it, and a pot
// of gold, a leprechaun's hat and clovers in the bottom corners. On an open book it goes on the right page; wide
// windows also get a rainbow ending in the bottom right corner. [startX] is where that page starts, [perched]
// puts things on the floating bar
@Composable
internal fun PatrickDecor(bottomInset: Dp, startX: Dp, perched: Boolean, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val colors = remember(scheme) { DecorColors.of(scheme) }
    val cloud = remember(scheme) { cloudColor(scheme.surface.luminance() < 0.5f) }
    val band = (WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 6.dp).coerceIn(34.dp, 64.dp)
    val arrive = rememberArrival()
    val cutouts = rememberCutouts()

    Box(modifier.fillMaxSize().clearAndSetSemantics { }) {
        Canvas(Modifier.fillMaxSize()) {
            val t = arrive.value
            val dp = density
            val x0 = startX.toPx()
            val room = size.width - x0
            val wide = startX.value > 0f || room > 520 * dp
            val ry = band.toPx()
            val scale = (band.value / 54f).coerceIn(0.62f, 1f)

            drawBunting(x0, size.width, ry, dp * scale, colors.wire, cutouts, t)
            val spots = if (wide) {
                listOf(0.26f to 0.78f, 0.34f to 0.84f, 0.42f to 0.76f, 0.5f to 0.84f, 0.57f to 0.78f)
            } else {
                listOf(0.38f to 0.82f, 0.47f to 0.78f, 0.55f to 0.84f)
            }
            for ((i, spot) in spots.withIndex()) {
                val r = (if (i % 2 == 0) 7.5f else 5.5f) * dp * scale
                val at = Offset(x0 + room * spot.first, ry * spot.second + r * 0.6f * (1f - t))
                if (cutouts.hit(Rect(at.x - r * 2.2f, at.y - r * 2.2f, at.x + r * 2.2f, at.y + r * 2.2f), 0f)) continue
                drawPatrickSkyThing(at, r, i, t)
            }

            val floor = size.height - bottomInset.toPx()
            if (!perched) drawPatrickFoot(x0, size.width, floor, dp, wide, t)
            if (wide) {
                // rainbow ending bottom right, a cloud at its foot and a pot of gold under it
                val lift = 1f - t
                val radius = 118 * dp
                val centre = Offset(size.width - radius - 16 * dp, size.height + 4 * dp + radius * 0.6f * lift)
                drawRainbow(centre, radius, radius * 0.075f, 0.92f * t)
                drawCloud(Offset(centre.x - radius * 0.93f, centre.y - 4 * dp), 44 * dp, cloud, t)
                drawPotOfGold(Offset(size.width - 38 * dp, size.height - 30 * dp + 60 * dp * lift), 58 * dp, t)
            }
        }
    }
}

// left page of an open book: bunting on top, a rainbow with clouds mid-page, pot of gold, hat and clovers at the foot
@Composable
internal fun PatrickPageDecor(modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val colors = remember(scheme) { DecorColors.of(scheme) }
    val cloud = remember(scheme) { cloudColor(scheme.surface.luminance() < 0.5f) }
    val arrive = rememberArrival()
    val cutouts = rememberCutouts()
    Canvas(modifier.fillMaxSize().clearAndSetSemantics { }) {
        val t = arrive.value
        val dp = density
        val w = size.width
        val h = size.height
        drawBunting(0f, w, 56 * dp, dp, colors.wire, cutouts, t)
        // small, in the free space under the profile card, clear of the menu rows
        val radius = minOf(w * 0.22f, 84 * dp, h * 0.1f)
        val centre = Offset(w * 0.5f, h * 0.33f + 14 * dp * (1f - t))
        drawRainbow(centre, radius, radius * 0.075f, 0.92f * t)
        drawCloud(Offset(centre.x - radius * 0.93f, centre.y - 2 * dp), radius * 0.4f, cloud, t)
        drawCloud(Offset(centre.x + radius * 0.93f, centre.y - 2 * dp), radius * 0.34f, cloud, t)
        val sky = listOf(0.12f to 0.26f, 0.88f to 0.28f, 0.17f to 0.33f, 0.83f to 0.2f)
        for ((i, spot) in sky.withIndex()) {
            val at = Offset(w * spot.first, h * spot.second + 12 * dp * (1f - t))
            if (cutouts.hit(Rect(at.x - 20 * dp, at.y - 20 * dp, at.x + 20 * dp, at.y + 20 * dp), 0f)) continue
            drawPatrickSkyThing(at, (if (i % 2 == 0) 9f else 7f) * dp, i, t)
        }
        drawPatrickFoot(0f, w, h, dp, wide = false, t = t)
    }
}

private fun cloudColor(dark: Boolean) = if (dark) Color.White.copy(alpha = 0.92f) else Color(0xFFBBD3EA)

// things on [floor] at both ends of [x0]..[x1]
private fun DrawScope.drawPatrickFoot(x0: Float, x1: Float, floor: Float, dp: Float, wide: Boolean, t: Float) {
    val lift = 1f - t
    fun pot(x: Float, width: Float) = drawPotOfGold(Offset(x, floor - width * 0.85f * 0.32f + width * 0.85f * lift), width, t)
    fun hat(x: Float, width: Float, tilt: Float) {
        val h = width * 0.95f
        drawLeprechaunHat(Offset(x, floor - h * 0.35f + h * lift), width, t, tilt)
    }
    fun clover(x: Float, size: Float, leaves: Int, tilt: Float = 0f) =
        drawShamrock(Offset(x, floor - size * 0.5f + size * 1.2f * lift), size, Clover, t, leaves, tilt)
    pot(x0 + 54 * dp, 52 * dp)
    hat(x0 + 112 * dp, 38 * dp, -8f)
    clover(x0 + 146 * dp, 26 * dp, 3, 6f)
    if (wide) {
        clover(x0 + 176 * dp, 22 * dp, 4, -10f)
        clover(x1 - 150 * dp, 24 * dp, 3, -6f)
        hat(x1 - 188 * dp, 34 * dp, 8f)
    } else {
        hat(x1 - 48 * dp, 46 * dp, 6f)
        clover(x1 - 90 * dp, 28 * dp, 4, 8f)
    }
}

// clover, coin or four-leaf clover under the bunting
private fun DrawScope.drawPatrickSkyThing(at: Offset, r: Float, index: Int, t: Float) {
    when (index % 3) {
        0 -> drawShamrock(at, r * 2.4f, CloverLight, t, 3, (index * 17 % 40 - 20).toFloat())
        1 -> drawCoin(at, r * 0.95f, t)
        else -> drawShamrock(at, r * 2.2f, Clover, t, 4, 12f)
    }
}

// pennants hung in swags along the top, in runs that end with a hook beside a camera hole
private fun DrawScope.drawBunting(x0: Float, x1: Float, ry: Float, unit: Float, wire: Color, cutouts: List<Rect>, t: Float) {
    val sag = ry * 0.3f
    val y = 2 * unit
    val runs = freeRuns(cutouts, x0, x1, ry, unit)
    translate(top = -ry * 0.8f * (1f - t)) {
        var n = 0
        for ((start, end) in runs) {
            val room = end - start
            if (room < 40 * unit) continue
            val swags = (room / (118 * unit)).roundToInt().coerceAtLeast(1)
            val step = room / swags
            for (i in 0 until swags) {
                val a = Offset(start + step * i, y)
                val c = Offset(start + step * (i + 0.5f), y + sag * 2f)
                val b = Offset(start + step * (i + 1), y)
                val path = Path().apply {
                    moveTo(a.x, a.y)
                    quadraticTo(c.x, c.y, b.x, b.y)
                }
                drawPath(path, wire.copy(alpha = wire.alpha * t), style = Stroke(1.6f * unit, cap = StrokeCap.Round))
                for (k in 1..6) {
                    val u = k / 7f
                    val v = 1f - u
                    val px = v * v * a.x + 2 * v * u * c.x + u * u * b.x
                    val py = v * v * a.y + 2 * v * u * c.y + u * u * b.y
                    val flag = Path().apply {
                        moveTo(px - 5.2f * unit, py)
                        lineTo(px + 5.2f * unit, py)
                        lineTo(px, py + 12f * unit)
                        close()
                    }
                    drawPath(flag, BuntingColors[n % BuntingColors.size].copy(alpha = t))
                    n++
                }
            }
            if (start > x0 + 1f) drawCircle(wire.copy(alpha = wire.alpha * t), 2.6f * unit, Offset(start, y))
            if (end < x1 - 1f) drawCircle(wire.copy(alpha = wire.alpha * t), 2.6f * unit, Offset(end, y))
        }
    }
}

// a clover with [leaves] heart-shaped leaves and a curved stem; [size] is about its full width
internal fun DrawScope.drawShamrock(center: Offset, size: Float, color: Color, alpha: Float = 1f, leaves: Int = 3, tilt: Float = 0f) {
    val r = size * 0.4f
    val c = color.copy(alpha = color.alpha * alpha)
    val dark = CloverDark.copy(alpha = 0.55f * alpha)
    rotate(tilt, center) {
        val stem = Path().apply {
            moveTo(center.x, center.y)
            quadraticTo(center.x + r * 0.1f, center.y + r * 1.0f, center.x + r * 0.55f, center.y + r * 1.55f)
        }
        drawPath(stem, CloverDark.copy(alpha = alpha), style = Stroke(r * 0.2f, cap = StrokeCap.Round))
        val step = 360f / leaves
        val first = if (leaves == 4) 45f else 0f
        for (i in 0 until leaves) {
            rotate(first + step * i, center) {
                val leaf = Path().apply {
                    moveTo(center.x, center.y)
                    cubicTo(
                        center.x - 1.1f * r, center.y - 0.55f * r,
                        center.x - 0.75f * r, center.y - 1.55f * r,
                        center.x, center.y - 0.95f * r,
                    )
                    cubicTo(center.x + 0.75f * r, center.y - 1.55f * r, center.x + 1.1f * r, center.y - 0.55f * r, center.x, center.y)
                    close()
                }
                drawPath(leaf, c)
                drawLine(dark, center, Offset(center.x, center.y - 0.75f * r), r * 0.08f, StrokeCap.Round)
            }
        }
    }
}

// a gold coin with a rim and a shine
internal fun DrawScope.drawCoin(center: Offset, r: Float, alpha: Float = 1f) {
    drawCircle(CoinDark.copy(alpha = alpha), r, center)
    drawCircle(Coin.copy(alpha = alpha), r * 0.82f, center)
    drawCircle(CoinDark.copy(alpha = 0.55f * alpha), r * 0.55f, center, style = Stroke(r * 0.09f))
    drawOval(Color.White.copy(alpha = 0.55f * alpha), Offset(center.x - r * 0.55f, center.y - r * 0.62f), Size(r * 0.42f, r * 0.24f))
}

// a rainbow standing on [center]: six bands, outer radius [outer], each [band] thick
private fun DrawScope.drawRainbow(center: Offset, outer: Float, band: Float, alpha: Float) {
    for ((i, color) in RainbowBands.withIndex()) {
        val radius = outer - band * (i + 0.5f)
        drawArc(
            color.copy(alpha = alpha),
            180f,
            180f,
            false,
            Offset(center.x - radius, center.y - radius),
            Size(radius * 2, radius * 2),
            style = Stroke(band * 1.04f),
        )
    }
}

// a flat bottomed cloud [width] wide
private fun DrawScope.drawCloud(center: Offset, width: Float, color: Color, alpha: Float) {
    val c = color.copy(alpha = color.alpha * alpha)
    drawCircle(c, width * 0.2f, Offset(center.x - width * 0.26f, center.y - width * 0.02f))
    drawCircle(c, width * 0.26f, Offset(center.x + width * 0.02f, center.y - width * 0.12f))
    drawCircle(c, width * 0.19f, Offset(center.x + width * 0.3f, center.y))
    drawRoundRect(
        c,
        Offset(center.x - width * 0.46f, center.y - width * 0.02f),
        Size(width * 0.96f, width * 0.2f),
        CornerRadius(width * 0.1f),
    )
}

// a black iron pot running over with gold; [width] is its full width
internal fun DrawScope.drawPotOfGold(center: Offset, width: Float, alpha: Float = 1f) {
    val h = width * 0.85f
    val rimY = center.y - h * 0.12f
    val rimRx = width * 0.46f
    val rimRy = h * 0.09f
    val bottom = center.y + h * 0.5f
    for (side in listOf(-1f, 1f)) {
        drawRoundRect(
            Iron.copy(alpha = alpha),
            Offset(center.x + side * width * 0.28f - width * 0.06f, bottom - h * 0.06f),
            Size(width * 0.12f, h * 0.1f),
            CornerRadius(width * 0.03f),
        )
    }
    drawOval(Color(0xFF1E2128).copy(alpha = alpha), Offset(center.x - rimRx, rimY - rimRy), Size(rimRx * 2, rimRy * 2))
    for (i in -3..3) {
        val x = center.x + i * width * 0.115f
        val y = rimY - h * 0.04f - (3 - kotlin.math.abs(i)) * h * 0.035f
        drawCoin(Offset(x, y), width * 0.085f, alpha)
    }
    for (dx in listOf(-0.07f, 0.07f, 0f)) {
        drawCoin(Offset(center.x + dx * width, rimY - h * 0.2f - (if (dx == 0f) h * 0.07f else 0f)), width * 0.08f, alpha)
    }
    val bodyTop = rimY - rimRy * 0.2f
    drawOval(
        Brush.verticalGradient(listOf(Color(0xFF5C6372), Iron, Color(0xFF2B2F38)), startY = bodyTop, endY = bottom),
        Offset(center.x - width / 2, bodyTop),
        Size(width, bottom - bodyTop),
        alpha,
    )
    drawOval(Color.White.copy(alpha = 0.22f * alpha), Offset(center.x - width * 0.34f, bodyTop + h * 0.1f), Size(width * 0.14f, h * 0.22f))
    drawSparkle(Offset(center.x + width * 0.34f, rimY - h * 0.34f), width * 0.1f, Color.White, alpha)
}

// a green top hat with a black band and a gold buckle; [width] is the brim
internal fun DrawScope.drawLeprechaunHat(center: Offset, width: Float, alpha: Float = 1f, tilt: Float = 0f) {
    rotate(tilt, center) {
        val h = width * 0.95f
        val brimY = center.y + h * 0.3f
        drawRoundRect(HatDark.copy(alpha = alpha), Offset(center.x - width / 2, brimY), Size(width, h * 0.2f), CornerRadius(h * 0.1f))
        val left = center.x - width * 0.3f
        val top = center.y - h * 0.5f
        val crown = Size(width * 0.6f, brimY + h * 0.04f - top)
        drawRoundRect(
            Brush.horizontalGradient(listOf(HatDark, HatGreen, HatDark), startX = left, endX = left + crown.width),
            Offset(left, top),
            crown,
            CornerRadius(width * 0.06f),
            alpha,
        )
        val bandTop = brimY - h * 0.2f
        drawRect(Color(0xFF111A14).copy(alpha = alpha), Offset(left, bandTop), Size(crown.width, h * 0.16f))
        val buckle = Size(width * 0.17f, h * 0.2f)
        drawRoundRect(
            Coin.copy(alpha = alpha),
            Offset(center.x - buckle.width / 2, bandTop - h * 0.02f),
            buckle,
            CornerRadius(width * 0.02f),
            style = Stroke(width * 0.035f),
        )
    }
}

// grass lumps on the floating bar's top edge with the day's things standing on them (snow's counterpart)
internal fun DrawScope.drawPatrickPerch() {
    val dp = density
    drawMound(60 * dp, 2 * dp, 76 * dp, Color(0xFF86E09A), Color(0xFF2FA35B))
    drawMound(size.width - 58 * dp, 2 * dp, 72 * dp, Color(0xFF86E09A), Color(0xFF2FA35B))
    drawLeprechaunHat(Offset(46 * dp, 2 * dp - 14 * dp), 36 * dp, 1f, tilt = -8f)
    drawShamrock(Offset(80 * dp, 2 * dp - 9 * dp), 24 * dp, Clover, 1f, 4, 8f)
    drawPotOfGold(Offset(size.width - 42 * dp, 2 * dp - 16 * dp), 38 * dp)
    drawShamrock(Offset(size.width - 76 * dp, 2 * dp - 8 * dp), 22 * dp, CloverLight, 1f, 3, -8f)
}
