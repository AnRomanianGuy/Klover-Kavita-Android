package com.romanianguy.klover.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.defaultPopTransitionSpec
import androidx.navigation3.ui.defaultPredictivePopTransitionSpec
import androidx.navigation3.ui.defaultTransitionSpec
import androidx.navigationevent.NavigationEvent

private const val SLIDE_MS = 360
private const val FADE_MS = 200
private const val PARALLAX = 3
private val Settle = CubicBezierEasing(0.2f, 0f, 0f, 1f)

private typealias NavScope = AnimatedContentTransitionScope<Scene<NavKey>>

// a series page opening from a cover or closing back onto it is choreographed by OpenTransition, which expects the stock fade
private fun keepsCoverFlight(from: NavKey?, to: NavKey?): Boolean =
    (from is SeriesKey || to is SeriesKey) && from !is ReaderKey && to !is ReaderKey

private fun slideForward() = slideInHorizontally(tween(SLIDE_MS, easing = Settle)) { it } togetherWith
    slideOutHorizontally(tween(SLIDE_MS, easing = Settle)) { -it / PARALLAX }

private fun slideBack() = slideInHorizontally(tween(SLIDE_MS, easing = Settle)) { -it / PARALLAX } togetherWith
    slideOutHorizontally(tween(SLIDE_MS, easing = Settle)) { it }

private fun crossFade() = fadeIn(tween(FADE_MS, delayMillis = 40)) togetherWith fadeOut(tween(FADE_MS / 2))

internal fun AppNavigator.forwardTransition(scope: NavScope, reduced: Boolean): ContentTransform {
    val move = lastMove
    return when {
        keepsCoverFlight(move.from, move.to) -> defaultTransitionSpec<NavKey>().invoke(scope)
        move.kind == MoveKind.Push && !reduced -> slideForward()
        else -> crossFade()
    }
}

internal fun AppNavigator.backTransition(scope: NavScope, reduced: Boolean): ContentTransform {
    val move = lastMove
    return when {
        keepsCoverFlight(move.from, move.to) -> defaultPopTransitionSpec<NavKey>().invoke(scope)
        reduced -> crossFade()
        else -> slideBack()
    }
}

// follows the finger: the page slides off with the swipe while the one under it comes forward
internal fun AppNavigator.swipeBackTransition(scope: NavScope, edge: Int): ContentTransform {
    val under = backStack.getOrNull(backStack.lastIndex - 1)
    if (!canPopInTab || keepsCoverFlight(top, under)) {
        return defaultPredictivePopTransitionSpec<NavKey>().invoke(scope, edge)
    }
    val side = if (edge == NavigationEvent.EDGE_RIGHT) -1 else 1
    val follow = tween<IntOffset>(SLIDE_MS, easing = LinearEasing)
    return slideInHorizontally(follow) { -side * it / PARALLAX } togetherWith slideOutHorizontally(follow) { side * it }
}
