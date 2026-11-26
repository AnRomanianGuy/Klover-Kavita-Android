package com.romanianguy.klover.ui.common

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.currentValueOf
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// short enough to feel instant, long enough that a quick tap still shows its press
private const val MIN_PRESS_MS = 90L
private const val PRESSED_LEVEL = 0.12f
private const val FOCUSED_LEVEL = 0.1f

// replaces the ripple: a flat tint that lands the moment the finger does and fades when it leaves
object PressHighlight : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = HighlightNode(interactionSource)

    override fun hashCode(): Int = -1

    override fun equals(other: Any?): Boolean = other === this
}

private class HighlightNode(private val source: InteractionSource) :
    Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private val level = Animatable(0f)
    private var job: Job? = null
    private var pressed = false
    private var focused = false
    private var pressedAt = 0L

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        pressed = true
                        pressedAt = SystemClock.uptimeMillis()
                        settle(PRESSED_LEVEL, tween(if (reduced()) 0 else 60))
                    }
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        pressed = false
                        val held = SystemClock.uptimeMillis() - pressedAt
                        settle(idleLevel(), tween(if (reduced()) 120 else 260), wait = MIN_PRESS_MS - held)
                    }
                    is FocusInteraction.Focus -> {
                        focused = true
                        if (!pressed) settle(FOCUSED_LEVEL, tween(120))
                    }
                    is FocusInteraction.Unfocus -> {
                        focused = false
                        if (!pressed) settle(0f, tween(120))
                    }
                }
            }
        }
    }

    private fun reduced() = currentValueOf(LocalAppSettings).reducedMotion()

    private fun idleLevel() = if (focused) FOCUSED_LEVEL else 0f

    // a newer touch replaces the one still waiting to fade out
    private fun settle(target: Float, spec: AnimationSpec<Float>, wait: Long = 0L) {
        job?.cancel()
        job = coroutineScope.launch {
            if (wait > 0) delay(wait)
            level.animateTo(target, spec)
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val alpha = level.value
        if (alpha > 0f) drawRect(currentValueOf(LocalContentColor).copy(alpha = alpha))
    }
}

// true from touch-down until the finger is up and the press has been visible for a beat
@Composable
fun rememberMinimumPress(down: Boolean): Boolean {
    var shown by remember { mutableStateOf(false) }
    val since = remember { LongArray(1) }
    LaunchedEffect(down) {
        if (down) {
            since[0] = SystemClock.uptimeMillis()
            shown = true
        } else {
            val left = MIN_PRESS_MS - (SystemClock.uptimeMillis() - since[0])
            if (left > 0) delay(left)
            shown = false
        }
    }
    return shown
}

@Composable
fun Modifier.pressScale(source: InteractionSource, pressedScale: Float = 0.92f): Modifier {
    val reduced = LocalAppSettings.current.reducedMotion()
    val down by source.collectIsPressedAsState()
    val pressed = rememberMinimumPress(down)
    // read in the graphics layer so the press doesn't recompose what it wraps
    val scale = animateFloatAsState(
        targetValue = if (pressed && !reduced) pressedScale else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium),
        label = "press-scale",
    )
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}
