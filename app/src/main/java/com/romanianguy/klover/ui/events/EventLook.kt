package com.romanianguy.klover.ui.events

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.romanianguy.klover.data.events.SeasonalEvent

// How one event looks: the decor over the screen, the decor for the left page of an open book, what sits on the floating
// bar, and how a profile that took the event is dressed (ring, badge in its corner, name in the editor).
internal class EventLook(
    @StringRes val name: Int,
    val ring: List<Color>,
    val badge: DrawScope.(corner: Offset, width: Float) -> Unit,
    val perch: DrawScope.() -> Unit,
    val decor: @Composable (bottomInset: Dp, startX: Dp, perched: Boolean, modifier: Modifier) -> Unit,
    val pageDecor: @Composable (modifier: Modifier) -> Unit,
)

internal fun SeasonalEvent.look(): EventLook = when (this) {
    SeasonalEvent.Halloween -> HalloweenLook
    SeasonalEvent.StPatricks -> PatrickLook
    SeasonalEvent.Christmas -> ChristmasLook
    SeasonalEvent.ChristmasNewYear -> NewYearLook
}

// Drawn over the app and never in the way of a touch. [startX] is where the page starts when a book is open on two
// pages, [perched] means the floating bar is up and the things sit on it instead of in the corners.
@Composable
fun SeasonalDecor(bottomInset: Dp, modifier: Modifier = Modifier, startX: Dp = 0.dp, perched: Boolean = false) {
    val look = LocalActiveEvent.current?.event?.look() ?: return
    look.decor(bottomInset, startX, perched, modifier)
}

// the left page of an open book gets decor too, drawn behind its controls so buttons, rows and cards stay on top
@Composable
fun SeasonalPageDecor(modifier: Modifier = Modifier) {
    val look = LocalActiveEvent.current?.event?.look() ?: return
    look.pageDecor(modifier)
}

// the event's things on the top corners of the floating bar: over it, or peeking out from behind with [behind]
@Composable
fun Modifier.eventPerch(behind: Boolean = false): Modifier {
    val sit = LocalActiveEvent.current?.event?.look()?.perch ?: return this
    return if (behind) {
        drawBehind(sit)
    } else {
        drawWithContent {
            drawContent()
            sit()
        }
    }
}
