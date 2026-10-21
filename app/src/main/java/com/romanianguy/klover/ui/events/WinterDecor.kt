package com.romanianguy.klover.ui.events

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.ColorScheme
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val Pine = Color(0xFF2F8050)
private val PineDark = Color(0xFF1E5A38)
private val PineLight = Color(0xFF56B17A)
private val Trunk = Color(0xFF74492A)
private val Ruby = Color(0xFFD83B3B)
private val Gold = Color(0xFFFFC94D)
private val Ice = Color(0xFF58A8F2)
private val Magenta = Color(0xFFE0479E)
private val Mint = Color(0xFF3FBF6F)
private val Cream = Color(0xFFFFF6E0)
private val Ink = Color(0xFF2A2A3A)

private val ChristmasBulbs = listOf(Ruby, Gold, Mint, Ice)
private val PartyColors = listOf(Gold, Magenta, Ice, Color.White, Ruby)

// the colours of the border and the picture of a profile in a winter event: red and green, with gold when the New Year
// has joined
internal val ChristmasRing = listOf(Ruby, Mint, Ruby, Mint, Ruby)
internal val NewYearRing = listOf(Ruby, Gold, Mint, Gold, Ruby)

private class WinterColors(val wire: Color, val flake: Color) {
    companion object {
        // the wire and the flakes lean on the app's own light or dark, so they are seen on both
        fun of(scheme: ColorScheme): WinterColors {
            val dark = scheme.surface.luminance() < 0.5f
            return WinterColors(
                wire = if (dark) lerp(Color(0xFF5BA676), scheme.tertiary, 0.1f) else lerp(Color(0xFF2C6B45), scheme.tertiary, 0.1f),
                flake = if (dark) Color.White.copy(alpha = 0.85f) else Color(0xFF6AA6DC),
            )
        }
    }
}

// What Christmas, and Christmas with the New Year, put on the screen. Drawn over the app and never in the way of a touch:
// a string of lights along the top (kept in the band of the status bar, clear of the top bar) with snowflakes under it,
// or fireworks, stars and confetti once the New Year is in, and trees and presents on the bottom corners, with a clock
// that is about to strike twelve beside them for the New Year. With a book open on two pages this goes on the right one,
// and there is more of it on a wide window. [startX] is where that page starts; [perched] says the trees sit on the
// floating bar instead of the corners
@Composable
internal fun WinterDecor(newYear: Boolean, bottomInset: Dp, startX: Dp, perched: Boolean, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val colors = remember(scheme) { WinterColors.of(scheme) }
    val band = (WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 6.dp).coerceIn(34.dp, 64.dp)
    val arrive = rememberArrival()
    val cutouts = rememberCutouts()

    Box(modifier.fillMaxSize().clearAndSetSemantics { }) {
        Canvas(Modifier.fillMaxSize()) {
            val t = arrive.value
            val dp = density
            val x0 = startX.toPx()
            val room = size.width - x0
            // a wide window, or the page of an open book, has room for more
            val wide = startX.value > 0f || room > 520 * dp
            val ry = band.toPx()
            val scale = (band.value / 54f).coerceIn(0.62f, 1f)

            drawGarland(x0, size.width, ry, dp * scale, colors.wire, newYear, cutouts, t)
            val spots = if (wide) {
                listOf(0.26f to 0.74f, 0.34f to 0.8f, 0.42f to 0.72f, 0.5f to 0.8f, 0.57f to 0.74f)
            } else {
                listOf(0.38f to 0.78f, 0.47f to 0.74f, 0.55f to 0.8f)
            }
            drawSky(spots, x0, room, ry, dp * scale, colors.flake, newYear, cutouts, t)

            val floor = size.height - bottomInset.toPx()
            if (!perched) {
                drawFoot(x0, size.width, floor, dp, wide, newYear, t)
            }
            if (wide) {
                // one big tree at the bottom right, its foot a little out of the screen
                val big = 104 * dp
                val h = big * 1.3f
                drawTree(Offset(size.width - 54 * dp, size.height - h * 0.42f + h * 0.5f * (1f - t)), big, t, tilt = -6f)
            }
        }
    }
}

// the left page of an open book: the lights across the top, the sky under them, trees and presents at the foot
@Composable
internal fun WinterPageDecor(newYear: Boolean, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val colors = remember(scheme) { WinterColors.of(scheme) }
    val arrive = rememberArrival()
    val cutouts = rememberCutouts()
    Canvas(modifier.fillMaxSize().clearAndSetSemantics { }) {
        val t = arrive.value
        val dp = density
        val w = size.width
        val h = size.height
        drawGarland(0f, w, 56 * dp, dp, colors.wire, newYear, cutouts, t)
        val sky = listOf(0.18f to 0.29f, 0.34f to 0.36f, 0.5f to 0.3f, 0.62f to 0.41f)
        for ((i, spot) in sky.withIndex()) {
            val r = (if (i % 2 == 0) 13f else 9f) * dp
            val at = Offset(w * spot.first, h * spot.second + 12 * dp * (1f - t))
            if (!cutouts.hit(Rect(at.x - r * 2.2f, at.y - r * 2.2f, at.x + r * 2.2f, at.y + r * 2.2f), 0f)) {
                drawSkyThing(at, r, i, colors.flake, newYear, t)
            }
        }
        drawFoot(0f, w, h, dp, wide = false, newYear = newYear, t = t)
    }
}

// trees and presents standing on [floor] at both ends of the span from [x0] to [x1]
private fun DrawScope.drawFoot(x0: Float, x1: Float, floor: Float, dp: Float, wide: Boolean, newYear: Boolean, t: Float) {
    val lift = 1f - t
    fun tree(x: Float, width: Float) {
        val h = width * 1.3f
        drawTree(Offset(x, floor - h * 0.35f + h * lift), width, t)
    }
    fun gift(x: Float, s: Float, body: Color, ribbon: Color, tilt: Float = 0f) {
        val h = s * 0.82f
        drawGift(Offset(x, floor - h * 0.4f + h * lift), s, body, ribbon, t, tilt)
    }
    tree(x0 + 40 * dp, 46 * dp)
    gift(x0 + 78 * dp, 24 * dp, Ruby, Gold, tilt = -4f)
    if (newYear) {
        // the party: two glasses touching, the clock a moment before midnight, balloons and a hat
        drawChampagne(Offset(x0 + 106 * dp, floor - 16 * dp + 34 * dp * lift), 34 * dp, t)
        drawClock(Offset(x0 + 140 * dp, floor - 14 * dp + 28 * dp * lift), 30 * dp, t)
    } else {
        gift(x0 + 101 * dp, 18 * dp, Ice, Color.White, tilt = 5f)
    }
    if (wide) {
        if (newYear) {
            drawPartyHat(Offset(x0 + 176 * dp, floor - 14 * dp + 28 * dp * lift), 28 * dp, Magenta, t, tilt = -8f)
            tree(x1 - 150 * dp, 38 * dp)
            drawBalloons(Offset(x1 - 186 * dp, floor + 6 * dp + 70 * dp * lift), dp, t)
        } else {
            gift(x0 + 134 * dp, 20 * dp, Mint, Gold)
            tree(x1 - 150 * dp, 38 * dp)
            gift(x1 - 182 * dp, 20 * dp, Gold, Ruby, tilt = 4f)
        }
    } else {
        tree(x1 - 44 * dp, 52 * dp)
        if (newYear) {
            drawBalloons(Offset(x1 - 90 * dp, floor + 6 * dp + 70 * dp * lift), dp, t)
            drawPartyHat(Offset(x1 - 126 * dp, floor - 12 * dp + 26 * dp * lift), 24 * dp, Magenta, t, tilt = 8f)
        } else {
            gift(x1 - 82 * dp, 22 * dp, Gold, Ruby, tilt = 3f)
        }
    }
}

private fun DrawScope.drawSky(spots: List<Pair<Float, Float>>, x0: Float, room: Float, ry: Float, unit: Float, flake: Color, newYear: Boolean, cutouts: List<Rect>, t: Float) {
    for ((i, spot) in spots.withIndex()) {
        val r = (if (i % 2 == 0) 7.5f else 5.5f) * unit
        val at = Offset(x0 + room * spot.first, ry * spot.second + r * 0.6f * (1f - t))
        if (cutouts.hit(Rect(at.x - r * 2.2f, at.y - r * 2.2f, at.x + r * 2.2f, at.y + r * 2.2f), 0f)) continue
        drawSkyThing(at, r, i, flake, newYear, t)
    }
    if (newYear) {
        // a little confetti on the top, in the colours of the party
        for (i in 0 until 26) {
            val x = x0 + room * (((i * 37) % 100) / 100f)
            val y = ry * (0.12f + ((i * 53) % 60) / 100f) + 6 * unit * (1f - t)
            if (cutouts.hit(Rect(x - 4 * unit, y - 4 * unit, x + 4 * unit, y + 4 * unit), 0f)) continue
            rotate((i * 47 % 180).toFloat(), Offset(x, y)) {
                drawRoundRect(
                    PartyColors[i % PartyColors.size].copy(alpha = 0.9f * t),
                    Offset(x - 2.4f * unit, y - 1.1f * unit),
                    Size(4.8f * unit, 2.2f * unit),
                    CornerRadius(0.6f * unit),
                )
            }
        }
    }
}

// a snowflake in the days before Christmas, and in the days after it every other one a firework or a star
private fun DrawScope.drawSkyThing(at: Offset, r: Float, index: Int, flake: Color, newYear: Boolean, t: Float) {
    when {
        !newYear -> drawSnowflake(at, r, flake, t)
        index % 3 == 0 -> drawFirework(at, r * 2.1f, PartyColors[index % PartyColors.size], t)
        index % 3 == 1 -> drawStar(at, r, Gold, t)
        else -> drawSparkle(at, r * 1.3f, Color.White, t)
    }
}

// pine and light along the top: a wire in swags with a bulb hanging from each of three points of every swag
private fun DrawScope.drawGarland(x0: Float, x1: Float, ry: Float, unit: Float, wire: Color, newYear: Boolean, cutouts: List<Rect>, t: Float) {
    val sag = ry * 0.3f
    val y = 2 * unit
    val palette = if (newYear) PartyColors else ChristmasBulbs
    // The wire is hung in runs. A camera hole on the top edge splits the span in two: each run ends at the top edge beside
    // the hole, with a small hook, and starts again on the other side, so nothing is cut through or half hidden
    val gaps = cutouts.filter { it.top < ry && it.bottom > 0f && it.right > x0 && it.left < x1 }.sortedBy { it.left }
    val runs = ArrayList<Pair<Float, Float>>()
    var from = x0
    for (gap in gaps) {
        val left = gap.left - 9 * unit
        if (left > from) runs += from to left
        from = maxOf(from, gap.right + 9 * unit)
    }
    if (from < x1) runs += from to x1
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
                if (newYear && i > 0) drawStreamer(a, ry * 0.9f, unit, PartyColors[(i + 1) % 3], t, i)
                for (k in 1..3) {
                    val u = k / 4f
                    val v = 1f - u
                    val px = v * v * a.x + 2 * v * u * c.x + u * u * b.x
                    val py = v * v * a.y + 2 * v * u * c.y + u * u * b.y
                    drawBulb(Offset(px, py + 5.5f * unit), 4.2f * unit, palette[n % palette.size], t)
                    n++
                }
            }
            // a hook where a run stops short of a hole
            if (start > x0 + 1f) drawCircle(wire.copy(alpha = wire.alpha * t), 2.6f * unit, Offset(start, y))
            if (end < x1 - 1f) drawCircle(wire.copy(alpha = wire.alpha * t), 2.6f * unit, Offset(end, y))
        }
    }
}

// a lit bulb: a halo, the glass with a bright spot, and its cap on the wire
private fun DrawScope.drawBulb(center: Offset, r: Float, color: Color, alpha: Float) {
    drawCircle(
        Brush.radialGradient(listOf(color.copy(alpha = 0.38f * alpha), Color.Transparent), center, r * 2.7f),
        r * 2.7f,
        center,
    )
    drawRoundRect(
        Color(0xFF59636E).copy(alpha = alpha),
        Offset(center.x - r * 0.42f, center.y - r * 1.5f),
        Size(r * 0.84f, r * 0.8f),
        CornerRadius(r * 0.15f),
    )
    drawCircle(color.copy(alpha = alpha), r, center)
    drawCircle(Color.White.copy(alpha = 0.6f * alpha), r * 0.3f, Offset(center.x - r * 0.3f, center.y - r * 0.3f))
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

// a snowflake: three arms across, each with two little branches at both ends
private fun DrawScope.drawSnowflake(center: Offset, r: Float, color: Color, alpha: Float) {
    val c = color.copy(alpha = color.alpha * alpha)
    val width = r * 0.16f
    for (i in 0 until 3) {
        rotate(i * 60f, center) {
            drawLine(c, Offset(center.x, center.y - r), Offset(center.x, center.y + r), width, StrokeCap.Round)
            for (end in listOf(-1f, 1f)) {
                val base = Offset(center.x, center.y + end * r * 0.55f)
                for (side in listOf(-1f, 1f)) {
                    drawLine(c, base, Offset(center.x + side * r * 0.24f, center.y + end * r * 0.8f), width, StrokeCap.Round)
                }
            }
        }
    }
}

// a firework that has just burst: rays long and short, each ending in a spark
private fun DrawScope.drawFirework(center: Offset, r: Float, color: Color, alpha: Float) {
    val c = color.copy(alpha = color.alpha * alpha)
    for (i in 0 until 12) {
        rotate(i * 30f, center) {
            val outer = if (i % 2 == 0) r else r * 0.7f
            drawLine(c.copy(alpha = c.alpha * 0.85f), Offset(center.x, center.y - r * 0.3f), Offset(center.x, center.y - outer), r * 0.1f, StrokeCap.Round)
            drawCircle(c, r * 0.1f, Offset(center.x, center.y - outer - r * 0.12f))
        }
    }
    drawCircle(c, r * 0.1f, center)
}

// a fir tree of three tiers with a star on the top and a few baubles; [width] is its full width, [alpha] fades it in
internal fun DrawScope.drawTree(center: Offset, width: Float, alpha: Float = 1f, tilt: Float = 0f) {
    val h = width * 1.3f
    rotate(tilt, center) {
        val top = center.y - h / 2
        val trunkH = h * 0.12f
        val base = center.y + h / 2 - trunkH
        val body = base - top
        drawRoundRect(
            Trunk.copy(alpha = alpha),
            Offset(center.x - width * 0.07f, base - trunkH * 0.3f),
            Size(width * 0.14f, trunkH * 1.3f),
            CornerRadius(width * 0.02f),
        )
        // (the width of a tier, where it starts)
        for ((wf, sf) in listOf(0.52f to 0f, 0.78f to 0.24f, 1f to 0.46f)) {
            val ty = top + body * sf
            val th = body * 0.54f
            val bw = width * wf
            val path = Path().apply {
                moveTo(center.x, ty)
                lineTo(center.x + bw / 2, ty + th)
                quadraticTo(center.x, ty + th + th * 0.1f, center.x - bw / 2, ty + th)
                close()
            }
            drawPath(
                path,
                Brush.verticalGradient(listOf(PineLight, Pine, PineDark), startY = ty, endY = ty + th),
                alpha = alpha,
            )
        }
        // (across, down, colour): across is a share of what half the tree is wide at that height
        val baubles = listOf(
            Triple(-0.45f, 0.45f, Ruby), Triple(0.4f, 0.4f, Gold), Triple(0f, 0.62f, Ice),
            Triple(-0.6f, 0.82f, Gold), Triple(0.55f, 0.8f, Ruby), Triple(0.02f, 0.9f, Magenta),
        )
        for ((u, f, color) in baubles) {
            val half = width / 2 * (0.12f + 0.88f * f) * 0.85f
            drawBauble(Offset(center.x + u * half, top + body * f), width * 0.05f, color, alpha)
        }
        drawStar(Offset(center.x, top - width * 0.01f), width * 0.12f, Gold, alpha)
    }
}

// a round bauble: the colour, a bright spot and a small gold cap
internal fun DrawScope.drawBauble(center: Offset, r: Float, color: Color, alpha: Float = 1f) {
    drawCircle(color.copy(alpha = alpha), r, center)
    drawCircle(Color.White.copy(alpha = 0.55f * alpha), r * 0.32f, Offset(center.x - r * 0.35f, center.y - r * 0.35f))
    drawRoundRect(
        Gold.copy(alpha = alpha),
        Offset(center.x - r * 0.28f, center.y - r * 1.2f),
        Size(r * 0.56f, r * 0.34f),
        CornerRadius(r * 0.1f),
    )
}

// a wrapped present with a ribbon and a bow: [size] is its width
private fun DrawScope.drawGift(center: Offset, size: Float, body: Color, ribbon: Color, alpha: Float, tilt: Float = 0f) {
    rotate(tilt, center) {
        val h = size * 0.82f
        val left = center.x - size / 2
        val top = center.y - h / 2
        drawRoundRect(body.copy(alpha = alpha), Offset(left, top + h * 0.2f), Size(size, h * 0.8f), CornerRadius(size * 0.06f))
        drawRoundRect(lerp(body, Color.Black, 0.18f).copy(alpha = alpha), Offset(left - size * 0.04f, top), Size(size * 1.08f, h * 0.26f), CornerRadius(size * 0.05f))
        drawRect(ribbon.copy(alpha = alpha), Offset(center.x - size * 0.07f, top), Size(size * 0.14f, h))
        val loop = Stroke(size * 0.06f)
        drawOval(ribbon.copy(alpha = alpha), Offset(center.x - size * 0.32f, top - h * 0.2f), Size(size * 0.3f, h * 0.24f), style = loop)
        drawOval(ribbon.copy(alpha = alpha), Offset(center.x + size * 0.02f, top - h * 0.2f), Size(size * 0.3f, h * 0.24f), style = loop)
        drawCircle(ribbon.copy(alpha = alpha), size * 0.07f, Offset(center.x, top - h * 0.04f))
    }
}

// a clock a moment before midnight: both hands up
private fun DrawScope.drawClock(center: Offset, size: Float, alpha: Float) {
    val r = size / 2
    drawCircle(Gold.copy(alpha = alpha), r, center)
    drawCircle(Cream.copy(alpha = alpha), r * 0.84f, center)
    for (i in 0 until 12) {
        rotate(i * 30f, center) {
            val inner = if (i % 3 == 0) 0.6f else 0.68f
            drawLine(Ink.copy(alpha = alpha), Offset(center.x, center.y - r * 0.78f), Offset(center.x, center.y - r * inner), r * 0.06f, StrokeCap.Round)
        }
    }
    drawLine(Ink.copy(alpha = alpha), center, Offset(center.x, center.y - r * 0.62f), r * 0.07f, StrokeCap.Round)
    rotate(-5f, center) {
        drawLine(Ink.copy(alpha = alpha), center, Offset(center.x, center.y - r * 0.4f), r * 0.1f, StrokeCap.Round)
    }
    drawCircle(Ruby.copy(alpha = alpha), r * 0.08f, center)
}

// a lump of snow lying on an edge: [width] wide, resting on [baseY], rounded at both ends and a little over the edge, with a
// smaller lump on top, so it reads as a pile and not as a wedge that sticks out past a rounded corner
private fun DrawScope.drawSnowMound(centerX: Float, baseY: Float, width: Float) {
    val sink = density * 1.5f
    val h = width * 0.2f
    val lump = Brush.verticalGradient(listOf(Color.White, Color(0xFFDCE9F7)), startY = baseY - h * 1.6f, endY = baseY + sink)
    drawRoundRect(lump, Offset(centerX - width / 2, baseY - h), Size(width, h + sink), CornerRadius((h + sink) / 2))
    drawRoundRect(lump, Offset(centerX - width * 0.3f, baseY - h * 1.6f), Size(width * 0.5f, h * 1.2f), CornerRadius(h * 0.6f))
}

// trees and presents on the top corners of the thing this is put on, such as the floating bar, with snow under them
internal fun DrawScope.drawWinterPerch(newYear: Boolean) {
    val dp = density
    // everything keeps in from the corners, where a rounded bar or card curves away from the edge
    drawSnowMound(60 * dp, 2 * dp, 76 * dp)
    drawSnowMound(size.width - 58 * dp, 2 * dp, 72 * dp)
    drawTree(Offset(46 * dp, 2 * dp - 38 * dp * 1.3f * 0.5f + 3 * dp), 38 * dp)
    if (newYear) {
        drawPartyHat(Offset(78 * dp, 2 * dp - 12 * dp), 24 * dp, Magenta, 1f, tilt = -8f)
        drawChampagne(Offset(size.width - 72 * dp, 2 * dp - 14 * dp), 30 * dp, 1f)
        drawClock(Offset(size.width - 42 * dp, 2 * dp - 12 * dp), 26 * dp, 1f)
        drawSparkle(Offset(size.width - 96 * dp, -6 * dp), 7 * dp, Color.White, 1f)
    } else {
        drawGift(Offset(76 * dp, 2 * dp - 8 * dp), 20 * dp, Ruby, Gold, 1f, tilt = -5f)
        drawGift(Offset(size.width - 44 * dp, 2 * dp - 10 * dp), 22 * dp, Gold, Ruby, 1f, tilt = 4f)
        drawGift(Offset(size.width - 70 * dp, 2 * dp - 7 * dp), 15 * dp, Ice, Color.White, 1f, tilt = -3f)
    }
}

private val Silver = Color(0xFFE6EDF5)

// a sparkle: four points, with the sides drawn in towards the middle
private fun DrawScope.drawSparkle(center: Offset, r: Float, color: Color, alpha: Float) {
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

// a curling paper streamer hanging from [from]
private fun DrawScope.drawStreamer(from: Offset, length: Float, unit: Float, color: Color, alpha: Float, seed: Int) {
    val path = Path().apply {
        moveTo(from.x, from.y)
        val steps = 6
        for (j in 1..steps) {
            val dx = sin((j + seed) * 1.3f) * 3.2f * unit
            lineTo(from.x + dx, from.y + length * j / steps)
        }
    }
    drawPath(path, color.copy(alpha = 0.9f * alpha), style = Stroke(2.2f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

// a party hat: a cone with dots, a pompom on the point and a gold brim; [size] is its height
private fun DrawScope.drawPartyHat(center: Offset, size: Float, color: Color, alpha: Float, tilt: Float = 0f) {
    rotate(tilt, center) {
        val w = size * 0.8f
        val top = center.y - size / 2
        val bottom = center.y + size / 2
        val cone = Path().apply {
            moveTo(center.x, top)
            lineTo(center.x + w / 2, bottom)
            lineTo(center.x - w / 2, bottom)
            close()
        }
        drawPath(cone, Brush.verticalGradient(listOf(lerp(color, Color.White, 0.25f), color), startY = top, endY = bottom), alpha = alpha)
        for ((dx, f) in listOf(-0.12f to 0.4f, 0.1f to 0.55f, -0.2f to 0.78f, 0.22f to 0.8f)) {
            drawCircle(Color.White.copy(alpha = 0.85f * alpha), size * 0.035f, Offset(center.x + dx * w, top + size * f))
        }
        drawRoundRect(Gold.copy(alpha = alpha), Offset(center.x - w / 2 - size * 0.03f, bottom - size * 0.07f), Size(w + size * 0.06f, size * 0.09f), CornerRadius(size * 0.04f))
        drawCircle(Gold.copy(alpha = alpha), size * 0.09f, Offset(center.x, top))
    }
}

// two glasses of champagne leaning together, with bubbles and a sparkle where they touch; [size] is the width
private fun DrawScope.drawChampagne(center: Offset, size: Float, alpha: Float) {
    val baseY = center.y + size * 0.55f
    rotate(14f, Offset(center.x - size * 0.2f, baseY)) { drawFlute(Offset(center.x - size * 0.2f, baseY), size, alpha) }
    rotate(-14f, Offset(center.x + size * 0.2f, baseY)) { drawFlute(Offset(center.x + size * 0.2f, baseY), size, alpha) }
    drawSparkle(Offset(center.x, center.y - size * 0.5f), size * 0.16f, Color.White, alpha)
}

private fun DrawScope.drawFlute(base: Offset, size: Float, alpha: Float) {
    val stem = size * 0.2f
    val glass = size * 0.62f
    val top = size * 0.3f
    val bottom = size * 0.08f
    val bowlBottom = base.y - stem
    val bowlTop = bowlBottom - glass
    drawRoundRect(Silver.copy(alpha = alpha), Offset(base.x - size * 0.12f, base.y - size * 0.04f), Size(size * 0.24f, size * 0.04f), CornerRadius(size * 0.02f))
    drawLine(Silver.copy(alpha = alpha), Offset(base.x, base.y - size * 0.03f), Offset(base.x, bowlBottom), size * 0.04f)
    val bowl = Path().apply {
        moveTo(base.x - top / 2, bowlTop)
        lineTo(base.x + top / 2, bowlTop)
        lineTo(base.x + bottom / 2, bowlBottom)
        lineTo(base.x - bottom / 2, bowlBottom)
        close()
    }
    drawPath(bowl, Color.White.copy(alpha = 0.2f * alpha))
    // the wine fills it up to a little below the rim
    val level = bowlTop + glass * 0.2f
    val widthAtLevel = bottom + (top - bottom) * 0.8f
    val wine = Path().apply {
        moveTo(base.x - widthAtLevel / 2, level)
        lineTo(base.x + widthAtLevel / 2, level)
        lineTo(base.x + bottom / 2, bowlBottom)
        lineTo(base.x - bottom / 2, bowlBottom)
        close()
    }
    drawPath(wine, Gold.copy(alpha = 0.92f * alpha))
    for ((dx, f) in listOf(-0.05f to 0.35f, 0.04f to 0.55f, -0.02f to 0.75f)) {
        drawCircle(Color.White.copy(alpha = 0.85f * alpha), size * 0.017f, Offset(base.x + dx * size, bowlTop + glass * f))
    }
    drawPath(bowl, Silver.copy(alpha = alpha), style = Stroke(size * 0.025f, join = StrokeJoin.Round))
}

// three balloons tied together at [tie]
private fun DrawScope.drawBalloons(tie: Offset, unit: Float, alpha: Float) {
    drawBalloon(Offset(tie.x - 10 * unit, tie.y - 52 * unit), 10 * unit, Magenta, tie, alpha)
    drawBalloon(Offset(tie.x + 9 * unit, tie.y - 60 * unit), 10 * unit, Gold, tie, alpha)
    drawBalloon(Offset(tie.x + 1 * unit, tie.y - 42 * unit), 9 * unit, Ice, tie, alpha)
}

private fun DrawScope.drawBalloon(center: Offset, r: Float, color: Color, tie: Offset, alpha: Float) {
    val knot = Offset(center.x, center.y + r * 1.15f)
    val string = Path().apply {
        moveTo(knot.x, knot.y)
        quadraticTo((knot.x + tie.x) / 2 + r * 0.5f, (knot.y + tie.y) / 2, tie.x, tie.y)
    }
    drawPath(string, Color.White.copy(alpha = 0.55f * alpha), style = Stroke(r * 0.07f, cap = StrokeCap.Round))
    drawOval(
        Brush.radialGradient(listOf(lerp(color, Color.White, 0.4f), color), Offset(center.x - r * 0.3f, center.y - r * 0.4f), r * 1.5f),
        Offset(center.x - r * 0.9f, center.y - r * 1.15f),
        Size(r * 1.8f, r * 2.3f),
        alpha,
    )
    val knotShape = Path().apply {
        moveTo(knot.x, knot.y - r * 0.05f)
        lineTo(knot.x - r * 0.22f, knot.y + r * 0.22f)
        lineTo(knot.x + r * 0.22f, knot.y + r * 0.22f)
        close()
    }
    drawPath(knotShape, color.copy(alpha = alpha))
    drawOval(Color.White.copy(alpha = 0.5f * alpha), Offset(center.x - r * 0.55f, center.y - r * 0.85f), Size(r * 0.32f, r * 0.5f))
}
