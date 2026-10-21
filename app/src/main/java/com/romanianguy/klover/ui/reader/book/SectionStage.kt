package com.romanianguy.klover.ui.reader.book

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.romanianguy.klover.R
import com.romanianguy.klover.ui.common.ErrorState
import com.romanianguy.klover.ui.common.LoadingState
import com.romanianguy.klover.ui.common.foldSettle
import com.romanianguy.klover.ui.reader.ReaderViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

private const val ARRIVAL_WAIT_MS = 1_500L
private const val WARM_FRAMES = 2
private const val SLOW_LOAD_MS = 500L

// One section as the page shows it: its number, what it parsed to, where it opens (a share of its screens) and the
// direction it came in from (1 from the right, -1 from the left, 0 no slide).
internal class Arrival(val key: Int, val section: Int, val model: BookModel, val start: Float, val direction: Int) {
    // what its BookView laid out, for the leaf
    val probe = BookProbe()
}

// the two sides of a leaf between sections: the screen it leaves and the one it lands on
internal class Turn(val from: List<Piece>, val to: List<Piece>, val forward: Boolean)

// What happens when the reader moves from one section to the next. A new section is brought in beside the old one, which
// stays until it is laid out; then the two slide (or, held like a book, a leaf turns). In the book posture the neighbouring
// sections also wait, laid out and hidden, so a finger can pull the leaf over the end of a section and a tap turns at once.
@Stable
internal class SectionStage(
    private val position: BookPosition,
    private val feed: SectionFeed,
    private val viewModel: ReaderViewModel,
    private val controller: BookPageController,
    private val scope: CoroutineScope,
) {
    var showing by mutableStateOf<Arrival?>(null)
    var arriving by mutableStateOf<Arrival?>(null)
    val standbys = mutableStateListOf<Arrival>()
    var readyKey by mutableIntStateOf(-1)

    // loading a section is taking long: say so over the old pages
    var slow by mutableStateOf(false)

    // the page is held like a book (columns that turn as pages), and animations are off; set on every composition
    var bookTurn = false
    var still = false

    val slide = Animatable(0f)
    val turn = Animatable(0f)
    var turning by mutableStateOf<Turn?>(null)

    // the leaf is on screen, so the pages themselves can step aside
    var turnLive by mutableStateOf(false)

    // A drag that went over into the next section: how far the old pages had been dragged (share of the width), which way
    // and how fast (widths a second), so the slide carries on from there instead of springing back first.
    var heldBy by mutableFloatStateOf(0f)
    var heldDirection by mutableIntStateOf(0)
    private var heldSpeed = 0f

    // the leaf pulled by a finger, or let go: how far it is turned (0 to 1) and which way (0 = none)
    var edgeDirection by mutableIntStateOf(0)
    var edge by mutableFloatStateOf(0f)

    // whether the last swipe went over into another section
    var crossing = false

    val idleController = BookPageController()

    private var arrivalKeys = 0

    // a leaf already turning, or a section on its way in, is not interrupted
    val busy: Boolean get() = edgeDirection != 0 || arriving != null

    // a section was loaded and parsed: show it, or bring it in after a turn
    fun show(model: BookModel?, section: Int) {
        val parsed = model ?: return
        // the section the leaf just turned to is already showing
        if (showing?.section == section) return
        val old = showing
        val step = if (old == null) 0 else section - old.section
        val next = Arrival(++arrivalKeys, section, parsed, position.resumeAt, if (step == 1 || step == -1) step else 0)
        if (old == null || next.direction == 0 || still) {
            showing = next
            arriving = null
            heldBy = 0f
        } else {
            arriving = next
        }
    }

    // the new section has reported in: slide to it, or turn the leaf
    suspend fun arrive(coming: Arrival?) {
        if (coming == null || readyKey != coming.key) return
        val from = showing?.probe?.screen()
        val to = coming.probe.screen()
        if (bookTurn && from != null && to != null) {
            turning = Turn(from, to, coming.direction > 0)
            turn.snapTo(0f)
            // draw the leaf and the pages under it once, standing still, so the first frames of the turn aren't the slow ones
            repeat(WARM_FRAMES) { withFrameNanos { } }
            turnLive = true
            turn.animateTo(1f, LeafSpring)
            turnLive = false
            turning = null
        } else {
            // carry on from where the pages were let go, if they were dragged
            val held = heldDirection == coming.direction
            slide.snapTo(if (held) heldBy else 0f)
            // draw the new pages once, out of sight, before they move in
            repeat(WARM_FRAMES) { withFrameNanos { } }
            slide.animateTo(1f, spring(dampingRatio = 1f, stiffness = 600f), initialVelocity = if (held) heldSpeed else 0f)
            heldSpeed = 0f
        }
        showing = coming
        arriving = null
        heldBy = 0f
        slide.snapTo(0f)
    }

    // show a section that never reports in anyway
    suspend fun giveUpWaiting(coming: Arrival?) {
        if (coming == null) return
        delay(ARRIVAL_WAIT_MS)
        readyKey = coming.key
    }

    suspend fun watchLoading() {
        slow = false
        if (feed.loading) {
            delay(SLOW_LOAD_MS)
            slow = true
        }
    }

    // at the last screen of a section the next one is made ready, at the first the one before it
    suspend fun prepareNeighbours() {
        if (!bookTurn) {
            standbys.clear()
            return
        }
        val on = showing ?: return
        val section = position.section
        if (arriving != null || on.section != section) return
        val wanted = buildList {
            if (position.screen >= position.screens - 1 && section < position.sections - 1) add(1)
            if (position.screen == 0 && section > 0) add(-1)
        }
        standbys.removeAll { it.direction !in wanted || it.section != section + it.direction }
        for (d in wanted) {
            if (standbys.any { it.direction == d }) continue
            val n = section + d
            val text = feed.text(n) ?: continue
            val parsed = withContext(Dispatchers.Default) { parseBookSection(text) }
            if (standbys.none { it.direction == d }) standbys += Arrival(++arrivalKeys, n, parsed, if (d > 0) 0f else 1f, d)
        }
    }

    // a tap, a key, a swipe that ended: the reader goes into the next (1) or the previous (-1) section
    fun turnInto(direction: Int) {
        if (turnToWaiting(direction)) return
        if (direction > 0) viewModel.notePages(1)
        crossing = true
        position.open(position.section + direction, if (direction > 0) 0f else 1f)
    }

    // the waiting section turns in at once, after the leaf has been drawn once standing still
    private fun turnToWaiting(direction: Int): Boolean {
        val waiting = standbys.firstOrNull { it.direction == direction } ?: return false
        if (!bookTurn || still || edgeDirection != 0 || waiting.probe.layout == null || showing?.probe?.layout == null) return false
        edgeDirection = direction
        edge = 0f
        scope.launch {
            repeat(WARM_FRAMES) { withFrameNanos { } }
            finishEdge(direction, 0f, 0f, true)
        }
        return true
    }

    // a finger pulls the leaf over the end of the section; false if nothing waits there
    fun edgeDrag(direction: Int, progress: Float): Boolean {
        if (!bookTurn || still) return false
        val waiting = standbys.firstOrNull { it.direction == direction } ?: return false
        if (waiting.probe.layout == null || showing?.probe?.layout == null) return false
        edgeDirection = direction
        edge = progress
        return true
    }

    fun edgeRelease(direction: Int, progress: Float, speed: Float, commit: Boolean) {
        scope.launch { finishEdge(direction, progress, speed, commit) }
    }

    // The leaf was let go at [from] (0 to 1), going [speed] widths a second: finish the turn or put it back.
    private suspend fun finishEdge(direction: Int, from: Float, speed: Float, commit: Boolean) {
        val waiting = standbys.firstOrNull { it.direction == direction }
        if (commit && waiting != null) {
            if (!still) animate(from, 1f, initialVelocity = speed, animationSpec = LeafSpring) { v, _ -> edge = v }
            if (direction > 0) viewModel.notePages(1)
            promote(waiting)
        } else if (!still) {
            animate(from, 0f, initialVelocity = -speed, animationSpec = LeafSpring) { v, _ -> edge = v }
        }
        edgeDirection = 0
        edge = 0f
    }

    // the leaf turned over to the waiting section: it's the one on the page now, as if it had been opened
    private fun promote(waiting: Arrival) {
        position.resumeAt = waiting.start
        position.section = waiting.section
        showing = waiting
        standbys.remove(waiting)
        position.screen = waiting.probe.current
        position.screens = waiting.probe.layout?.count ?: 1
        controller.speech = waiting.model.speech
        position.text = waiting.model.speech
        position.textReady = true
    }

    // a swipe let go past the end of the section: the pages stay where they were until the slide takes over
    fun swipeOut(direction: Int, travel: Float, speed: Float): Boolean {
        if (!crossing || still) return false
        heldDirection = direction
        heldBy = travel.coerceIn(0f, 0.9f)
        heldSpeed = speed.coerceIn(0f, 6f)
        return true
    }
}

private val LeafSpring = spring<Float>(dampingRatio = 1f, stiffness = 260f)

@Composable
internal fun rememberSectionStage(
    position: BookPosition,
    feed: SectionFeed,
    model: BookModel?,
    viewModel: ReaderViewModel,
    controller: BookPageController,
    bookTurn: Boolean,
    still: Boolean,
): SectionStage {
    val scope = rememberCoroutineScope()
    val stage = remember(position) { SectionStage(position, feed, viewModel, controller, scope) }
    SideEffect {
        stage.bookTurn = bookTurn
        stage.still = still
    }
    LaunchedEffect(model) { stage.show(model, feed.htmlSection) }
    val incoming = stage.arriving
    LaunchedEffect(incoming?.key, stage.readyKey) { stage.arrive(incoming) }
    LaunchedEffect(incoming?.key) { stage.giveUpWaiting(incoming) }
    LaunchedEffect(feed.loading) { stage.watchLoading() }
    LaunchedEffect(stage.showing?.section) { stage.showing?.section?.let { feed.prefetch(it) } }
    LaunchedEffect(stage.showing?.key, position.screen, position.screens, bookTurn, stage.arriving?.key) { stage.prepareNeighbours() }
    return stage
}

// for pages that are on their way out or only wait: they answer nothing
private val QuietListener = object : BookPageListener {
    override fun onReady(index: Int, total: Int) = Unit
    override fun onPage(index: Int, total: Int) = Unit
    override fun onSwipe(direction: Int) = Unit
    override fun onTap(zone: Int) = Unit
    override fun onSpeechScreen(index: Int) = Unit
    override fun onWordLong(offset: Int) = Unit
    override fun onLink(section: Int) = Unit
    override fun onExternalLink(url: String) = Unit
}

// the BookViews of the stage: the section on show, those waiting beside it and the one coming in, with the leaf over them
// while it turns
@Composable
internal fun SectionStageHost(
    stage: SectionStage,
    feed: SectionFeed,
    style: BookStyle,
    controller: BookPageController,
    listener: BookPageListener,
    images: BookImages,
    pageModifier: Modifier,
    // where the fold of the book is, or null when the page is not held like a book
    foldX: Float?,
    windowWidthPx: Float,
    settlesOnFold: Boolean,
) {
    if (feed.failed) {
        ErrorState(stringResource(R.string.error_generic), onRetry = feed::retry)
        return
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    for (slot in listOfNotNull(stage.showing) + stage.standbys.toList() + listOfNotNull(stage.arriving)) {
        key(slot.key) {
            val coming = slot === stage.arriving
            val parked = stage.standbys.contains(slot)
            val leaving = stage.arriving != null && slot === stage.showing
            val direction = if (coming) slot.direction else stage.arriving?.direction ?: 0
            BookView(
                model = slot.model,
                style = style,
                start = BookStart(slot.start),
                controller = if (leaving || parked) stage.idleController else controller,
                listener = when {
                    leaving || parked -> QuietListener
                    coming -> remember(slot.key) {
                        object : BookPageListener by listener {
                            override fun onReady(index: Int, total: Int) {
                                listener.onReady(index, total)
                                stage.readyKey = slot.key
                            }
                        }
                    }
                    else -> listener
                },
                images = images,
                modifier = pageModifier
                    .foldSettle(settlesOnFold)
                    .graphicsLayer {
                        // pages let go in a drag stay put until the slide takes over
                        val progress = max(stage.slide.value, stage.heldBy)
                        translationX = when {
                            coming -> direction * windowWidthPx * (1f - progress)
                            leaving -> -direction * windowWidthPx * progress
                            stage.arriving == null -> -stage.heldDirection * windowWidthPx * stage.heldBy
                            else -> 0f
                        }
                        // new pages stay hidden until laid out; the leaf shows them while it turns
                        val hidden = parked || stage.turnLive || (stage.edgeDirection != 0 && stage.edge > 0f) ||
                            (coming && stage.readyKey != slot.key)
                        alpha = if (hidden) 0f else 1f
                    },
                fold = foldX,
                probe = slot.probe,
                interactive = !parked,
            )
        }
    }
    if (stage.edgeDirection != 0) {
        // the leaf turning over the end of the section to the waiting one (pulled or let go)
        val here = stage.showing?.probe?.screen()
        val there = stage.standbys.firstOrNull { it.direction == stage.edgeDirection }?.probe?.screen()
        if (here != null && there != null) {
            Leaf(here, there, stage.edgeDirection > 0, { stage.edge }, stage, style, images, foldX, windowWidthPx, rtl)
        }
    }
    stage.turning?.let { t -> Leaf(t.from, t.to, t.forward, { stage.turn.value }, stage, style, images, foldX, windowWidthPx, rtl) }
    if (stage.showing == null || (stage.slow && feed.loading)) LoadingState()
}

// The leaf between two sections: forward, the right page of the old section turns over onto the new one; back, the left
// page turns back onto the earlier section. [progress] runs 0 to 1 in the direction of the turn.
@Composable
private fun Leaf(
    from: List<Piece>,
    to: List<Piece>,
    forward: Boolean,
    progress: () -> Float,
    stage: SectionStage,
    style: BookStyle,
    images: BookImages,
    foldX: Float?,
    windowWidthPx: Float,
    rtl: Boolean,
) {
    val pages = remember(from, to, forward) { BookLayout(if (forward) listOf(from, to) else listOf(to, from)) }
    FlippingScreens(
        layout = pages,
        current = if (forward) 0 else 1,
        offset = { if (forward) -progress() * windowWidthPx else progress() * windowWidthPx },
        size = IntSize(windowWidthPx.toInt(), 1),
        fold = foldX ?: (windowWidthPx / 2f),
        rtl = rtl,
        style = style,
        controller = stage.idleController,
        images = images,
    )
}
