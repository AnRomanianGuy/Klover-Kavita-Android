package com.romanianguy.klover.ui.reader.book

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.romanianguy.klover.R
import com.romanianguy.klover.data.prefs.PageTurn
import com.romanianguy.klover.ui.reader.pageActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

interface BookPageListener {
    fun onReady(index: Int, total: Int)

    fun onPage(index: Int, total: Int)

    fun onSwipe(direction: Int)

    // a swipe let go past the first or last screen: the reader may be opening the next section. If it is, it answers true and
    // takes the page from where it was let go ([travel] share of the width dragged, [speed] widths a second)
    fun onSwipeOut(direction: Int, travel: Float, speed: Float): Boolean = false

    // a drag over the end of the section (or back over its start): [progress] (0 to 1) is how far the leaf is pulled. The reader
    // answers true if it shows that leaf itself; this view then keeps still and calls [onEdgeRelease] when the finger lets go
    // ([speed] in widths a second, [commit] says finish the turn or put the leaf back)
    fun onEdgeDrag(direction: Int, progress: Float): Boolean = false

    fun onEdgeRelease(direction: Int, progress: Float, speed: Float, commit: Boolean) = Unit

    fun onTap(zone: Int)

    fun onSpeechScreen(index: Int)

    fun onWordLong(offset: Int)

    // a tap on text; true when the reader took it (it opened a highlight), so the tap does no more
    fun onTextTap(offset: Int): Boolean = false

    fun onLink(link: BookLink)

    fun onExternalLink(url: String)
}

internal class Highlight(val sentenceFrom: Int, val sentenceTo: Int, val wordFrom: Int, val wordTo: Int) {
    val active get() = sentenceFrom >= 0

    companion object {
        val None = Highlight(-1, -1, -1, -1)
    }
}

// a stretch of the section's text kept marked in a colour (a highlight), with a line under it when it carries a note
internal data class Marked(val from: Int, val until: Int, val color: Color, val noted: Boolean)

internal class BookProbe {
    var layout: BookLayout? = null
    var current: Int = 0

    fun screen(): List<Piece>? = layout?.screens?.getOrNull(current)
}

@Stable
class BookPageController {
    internal var speech: String = ""
    internal val requests = Channel<Int>(Channel.UNLIMITED)
    internal var marked by mutableStateOf(Highlight.None)
    internal val speechRequests = Channel<Int>(Channel.UNLIMITED)

    // the highlights in the section on show, and the matches of a search with the one being looked at
    internal var highlights by mutableStateOf<List<Marked>>(emptyList())
    internal var found by mutableStateOf<List<IntRange>>(emptyList())
    internal var foundNow by mutableStateOf<IntRange?>(null)

    // the stretch of the section's text the reader has picked, null for none
    private var pickedState by mutableStateOf<IntRange?>(null)

    // how much of the picked highlight is drawn, 0 to 1, from its start. It starts again at 0 in the same frame a pick is
    // made, so the full highlight is never seen for a frame before it grows
    var pickSwell by mutableFloatStateOf(1f)

    // what is drawn: the pick, and for a moment after it is let go, while the mark retracts
    var drawn by mutableStateOf<IntRange?>(null)
        internal set

    // true while the mark is wiped off from its first letter to its last, so it shrinks towards the end
    var retreating by mutableStateOf(false)
        internal set

    var picked: IntRange?
        get() = pickedState
        set(value) {
            if (pickedState == null && value != null) {
                pickSwell = 0f
                retreating = false
            }
            // a pick that grows keeps drawing the old range until the reader has stretched it to the new one
            val widening = pickedState != null && value != null && drawn != null
            pickedState = value
            if (value != null && !widening) drawn = value
        }

    // the text positions the screen on show covers, from where it starts to where the next screen starts
    var screenStart by mutableIntStateOf(0)
        internal set
    var screenEnd by mutableIntStateOf(0)
        internal set

    // how a turn within a section looks; the reader keeps it current
    internal var turn by mutableStateOf(PageTurn.Slide)

    var textLeft by mutableIntStateOf(0)
        internal set

    fun goTo(screen: Int) {
        requests.trySend(screen.coerceAtLeast(0))
    }

    fun speechText(): String = speech

    // turns to the screen the text position is on
    fun goToSpeech(offset: Int) {
        speechRequests.trySend(offset)
    }

    fun highlight(sentenceStart: Int, sentenceEnd: Int, wordStart: Int, wordEnd: Int) {
        marked = if (sentenceStart < 0) Highlight.None else Highlight(sentenceStart, sentenceEnd, wordStart, wordEnd)
    }
}

@Composable
internal fun BookView(
    model: BookModel,
    style: BookStyle,
    start: BookStart,
    controller: BookPageController,
    listener: BookPageListener,
    images: BookImages,
    modifier: Modifier = Modifier,
    // where the book's fold is (x in view pixels) when the columns are the two pages of a book; null to slide screens
    fold: Float? = null,
    probe: BookProbe? = null,
    // false for a view that only waits, laid out: it takes no touches
    interactive: Boolean = true,
) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val resolver = LocalFontFamilyResolver.current
    val scope = rememberCoroutineScope()
    val currentListener = rememberUpdatedState(listener)
    val currentStyle = rememberUpdatedState(style)
    val flips = fold != null && style.columns == 2
    val page = animatedPageColor(style.background)
    val spring = spring<Float>(dampingRatio = 1f, stiffness = if (flips) 260f else 600f)

    var size by remember { mutableStateOf(IntSize.Zero) }
    val sizes = remember(model) { mutableStateMapOf<String, IntSize>() }
    val fontFamilies = remember(model) { mutableStateMapOf<String, FontFamily>() }
    var measured by remember(model) { mutableStateOf(model.images.isEmpty() && model.fonts.isEmpty()) }
    var layout by remember(model) { mutableStateOf<BookLayout?>(null) }
    var current by remember(model) { mutableIntStateOf(0) }
    var offset by remember(model) { mutableFloatStateOf(0f) }
    val place = remember(model) { intArrayOf(start.speech, 0) } // [anchor, 1 once reported ready]
    val animation = remember(model) { arrayOfNulls<Job>(1) }
    // finger speed at release (px/s, signed like the drag) so the page carries on at that speed
    val released = remember(model) { floatArrayOf(0f) }
    var edgeDir by remember(model) { mutableIntStateOf(0) }

    LaunchedEffect(model) {
        controller.speech = model.speech
        if (model.images.isEmpty() && model.fonts.isEmpty()) return@LaunchedEffect
        val gate = Semaphore(6)
        coroutineScope {
            val jobs = model.images.map { src ->
                launch { gate.withPermit { images.size(src)?.let { sizes[src] = it } } }
            } + model.fonts.groupBy { it.family }.map { (family, list) ->
                launch {
                    val loaded = list.mapNotNull { f ->
                        images.fontFile(f.src)?.let { file ->
                            val weight = if (f.bold) FontWeight.Bold else FontWeight.Normal
                            val slant = if (f.italic) FontStyle.Italic else FontStyle.Normal
                            Font(file, weight, slant)
                        }
                    }
                    if (loaded.isNotEmpty()) fontFamilies[family] = FontFamily(loaded)
                }
            }
            withTimeoutOrNull(IMAGE_SIZE_WAIT_MS) { jobs.joinAll() }
            measured = true
        }
    }

    fun publish(l: BookLayout) {
        probe?.layout = l
        probe?.current = current
        controller.textLeft = if (l.hasText) (model.speech.length - l.firstSpeechOn(current)).coerceAtLeast(0) else 0
        controller.screenStart = if (l.hasText) l.firstSpeechOn(current) else 0
        controller.screenEnd = if (l.hasText && current + 1 < l.count) l.firstSpeechOn(current + 1) else model.speech.length
    }

    LaunchedEffect(model, style, size, measured) {
        if (size == IntSize.Zero || !measured) return@LaunchedEffect
        snapshotFlow { sizes.toMap() to fontFamilies.toMap() }.collectLatest { (known, loadedFonts) ->
            val result = withContext(Dispatchers.Default) {
                layoutBook(
                    model,
                    style,
                    size.width,
                    size.height,
                    density,
                    direction,
                    resolver,
                    known,
                    loadedFonts,
                ) { ensureActive() }
            }
            layout = result
            current = if (place[0] < 0) {
                (start.fraction * (result.count - 1)).roundToInt()
            } else {
                result.screenOfSpeech(place[0])
            }.coerceIn(0, result.count - 1)
            offset = 0f
            place[0] = if (result.hasText) result.firstSpeechOn(current) else -1
            publish(result)
            if (place[1] == 0) {
                place[1] = 1
                currentListener.value.onReady(current, result.count)
            } else {
                currentListener.value.onPage(current, result.count)
            }
        }
    }

    fun settled(l: BookLayout) {
        place[0] = if (l.hasText) l.firstSpeechOn(current) else -1
        publish(l)
        currentListener.value.onPage(current, l.count)
    }

    suspend fun moveTo(target: Int) {
        val l = layout ?: return
        val to = target.coerceIn(0, l.count - 1)
        val width = size.width.toFloat()
        if (to == current) {
            if (offset != 0f) animate(offset, 0f, animationSpec = spring) { v, _ -> offset = v }
            return
        }
        if (abs(to - current) == 1 && width > 0f && controller.turn != PageTurn.Instant) {
            val target = -(to - current) * width
            // release speed if it points the way the page is going; taps and keys start from rest
            val speed = released[0].takeIf { it * (target - offset) > 0f } ?: 0f
            released[0] = 0f
            animate(offset, target, initialVelocity = speed, animationSpec = spring) { v, _ -> offset = v }
        }
        current = to
        offset = 0f
        settled(l)
    }

    LaunchedEffect(controller, model) {
        for (target in controller.requests) {
            val job = scope.launch { moveTo(target) }
            animation[0] = job
            job.join()
        }
    }

    LaunchedEffect(controller, model) {
        for (offset in controller.speechRequests) {
            val l = layout ?: continue
            val job = scope.launch { moveTo(l.screenOfSpeech(offset)) }
            animation[0] = job
            job.join()
        }
    }

    LaunchedEffect(controller, model) {
        snapshotFlow { controller.marked }.collect { mark ->
            val l = layout ?: return@collect
            if (!mark.active) return@collect
            val at = if (mark.wordFrom >= 0 && mark.wordTo > mark.wordFrom) mark.wordFrom else mark.sentenceFrom
            val screen = l.screenOfSpeech(at)
            if (screen != current) currentListener.value.onSpeechScreen(screen)
        }
    }

    // Vertical text is read from the right, so its pages turn from the right: the next page comes in from the left and a
    // swipe to the right goes on. [offset] keeps counting the other way round (negative towards the next page) and the
    // screens, the touches and the speed are mirrored where they meet the screen, and so are a spread's two pages
    fun sign(): Float = if (layout?.vertical == true) -1f else 1f
    val slop = with(density) { 8.dp.toPx() }
    val dragState = rememberDraggableState { moved ->
        val l = layout ?: return@rememberDraggableState
        val delta = moved * sign()
        val width = size.width.toFloat()
        val next = offset + delta
        if (flips && width > 0f) {
            val over = when {
                edgeDir != 0 -> edgeDir
                next < 0f && current == l.count - 1 -> 1
                next > 0f && current == 0 -> -1
                else -> 0
            }
            if (over != 0 && currentListener.value.onEdgeDrag(over, (-over * next / width).coerceIn(0f, 1f))) {
                edgeDir = over
                offset = next.coerceIn(-width, width)
                return@rememberDraggableState
            }
        }
        val resisted = (offset > 0f && current == 0) || (offset < 0f && current == l.count - 1) ||
            (offset == 0f && ((delta > 0f && current == 0) || (delta < 0f && current == l.count - 1)))
        offset = (offset + if (resisted) delta * 0.35f else delta).coerceIn(-width, width)
    }

    val actions = pageActions(
        next = { currentListener.value.onTap(1) },
        previous = { currentListener.value.onTap(-1) },
        controls = { currentListener.value.onTap(0) },
    )
    Box(
        modifier
            .drawBehind { drawRect(page.value) }
            .onSizeChanged { size = it }
            .then(if (interactive) Modifier.semantics { customActions = actions } else Modifier)
            // a waiting view has no touch handling at all, or it would steal the touches from the page under it
            .then(if (!interactive) Modifier else Modifier.pointerInput(model) {
                detectTapGestures(
                    onLongPress = { at ->
                        val l = layout ?: return@detectTapGestures
                        if (offset == 0f) hit(l.screens.getOrNull(current), at, slop)?.let { currentListener.value.onWordLong(it.speech) }
                    },
                    onTap = { at ->
                        val l = layout ?: return@detectTapGestures
                        if (offset != 0f) return@detectTapGestures
                        val touched = hit(l.screens.getOrNull(current), at, slop)
                        val link = touched?.link
                        val f = at.x / size.width
                        val edge = currentStyle.value.tapEdge
                        val zone = if (f < edge) -1 else if (f > 1f - edge) 1 else 0
                        when {
                            link != null && (link.section != null || link.anchor != null) -> currentListener.value.onLink(link)
                            link?.url != null -> currentListener.value.onExternalLink(link.url)
                            touched != null && currentListener.value.onTextTap(touched.speech) -> Unit
                            else -> currentListener.value.onTap(if (sign() < 0f) -zone else zone)
                        }
                    },
                )
            }
            .draggable(
                state = dragState,
                orientation = Orientation.Horizontal,
                onDragStarted = { animation[0]?.cancel() },
                onDragStopped = { raw ->
                    val velocity = raw * sign()
                    val width = size.width.toFloat()
                    if (edgeDir != 0) {
                        // the reader's leaf over the section end: finish it if pulled far enough or flung, else put it back
                        val over = edgeDir
                        val progress = if (width > 0f) abs(offset) / width else 0f
                        val toward = if (over > 0) -velocity else velocity
                        edgeDir = 0
                        offset = 0f
                        val finish = progress > 0.2f || toward > FLING
                        currentListener.value.onEdgeRelease(over, progress, if (width > 0f) toward / width else 0f, finish)
                        return@draggable
                    }
                    val dir = when {
                        offset < -width * 0.2f || (velocity < -FLING && offset < 0f) -> 1
                        offset > width * 0.2f || (velocity > FLING && offset > 0f) -> -1
                        else -> 0
                    }
                    released[0] = if (dir != 0) velocity else 0f
                    if (dir != 0) {
                        currentListener.value.onSwipe(dir)
                    }
                    val l = layout
                    val moves = dir != 0 && l != null && (current + dir) in 0 until l.count
                    if (!moves) {
                        val taken = dir != 0 && width > 0f &&
                            currentListener.value.onSwipeOut(dir, abs(offset) / width, abs(velocity) / width)
                        released[0] = 0f
                        if (taken) {
                            offset = 0f
                        } else {
                            animation[0] = scope.launch {
                                animate(offset, 0f, initialVelocity = velocity, animationSpec = spring) { v, _ -> offset = v }
                            }
                        }
                    }
                },
            )),
    ) {
        val l = layout
        if (l != null && size.width > 0) {
            if (flips) {
                FlippingScreens(
                    l,
                    current,
                    { if (edgeDir != 0) 0f else offset },
                    size,
                    fold,
                    direction == LayoutDirection.Rtl || l.vertical,
                    style,
                    controller,
                    images,
                    mirrored = l.vertical,
                )
            } else {
                for (i in current - 1..current + 1) {
                    if (i !in 0 until l.count) continue
                    key(i) {
                        BookScreen(
                            pieces = l.screens.getOrElse(i) { emptyList() },
                            style = style,
                            controller = controller,
                            images = images,
                            description = if (i == current) screenDescription(l.screens.getOrElse(i) { emptyList() }, i, l.count) else null,
                            modifier = Modifier.graphicsLayer {
                                if (controller.turn == PageTurn.Fade) {
                                    // the pages stay put: the one leaving fades out as the one arriving fades in
                                    val arriving = if (offset < 0f) current + 1 else current - 1
                                    val t = if (arriving in 0 until l.count) (abs(offset) / this.size.width).coerceIn(0f, 1f) else 0f
                                    alpha = if (i == current) 1f - t else if (i == arriving) t else 0f
                                } else {
                                    translationX = sign() * (offset + (i - current) * this.size.width)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

private const val SETTLED = 0.002f

@Composable
internal fun FlippingScreens(
    layout: BookLayout,
    current: Int,
    offset: () -> Float,
    size: IntSize,
    fold: Float,
    rtl: Boolean,
    style: BookStyle,
    controller: BookPageController,
    images: BookImages,
    // the offset counts the other way round (vertical text), so a lone page follows the finger the other way
    mirrored: Boolean = false,
) {
    val density = LocalDensity.current
    val width = size.width.toFloat()
    val camera = 22f * density.density
    fun position() = current - offset() / width

    for (i in current - 1..current + 1) {
        if (i !in 0 until layout.count) continue
        key(i) {
            fun partnerMissing(r: Float) = (r > 0f && i - 1 !in 0 until layout.count) || (r < 0f && i + 1 !in 0 until layout.count)
            BookScreen(
                pieces = layout.screens.getOrElse(i) { emptyList() },
                style = style,
                controller = controller,
                images = images,
                description = if (i == current) screenDescription(layout.screens.getOrElse(i) { emptyList() }, i, layout.count) else null,
                modifier = Modifier
                    .graphicsLayer {
                        if (i == current && partnerMissing(i - position())) translationX = if (mirrored) -offset() else offset()
                    }
                    .drawWithContent {
                        val r = i - position()
                        val whole = abs(r) <= SETTLED || partnerMissing(r)
                        when {
                            // a screen a whole turn away must be gone as soon as the landing one counts as at rest
                            abs(r) >= 1f - SETTLED && !whole -> Unit
                            whole -> this.drawContent()
                            else -> {
                                val leftShows = if (rtl) r >= 0f else r <= 0f
                                if (leftShows) {
                                    clipRect(0f, 0f, fold, this.size.height) { this@drawWithContent.drawContent() }
                                } else {
                                    clipRect(fold, 0f, this.size.width, this.size.height) { this@drawWithContent.drawContent() }
                                }
                            }
                        }
                    },
            )
        }
    }

    for (lower in current - 1..current) {
        if (lower < 0 || lower + 1 >= layout.count) continue
        key(lower) {
            fun t() = (position() - lower).coerceIn(0f, 1f)
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val t = position() - lower
                        alpha = if (t > SETTLED && t < 1f - SETTLED) 1f else 0f
                    },
            ) {
                // forward, left-to-right books turn the right column to the left, right-to-left the opposite
                for (out in listOf(true, false)) {
                    val screen = if (out) lower else lower + 1
                    val onRight = if (out) !rtl else rtl
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val t = t()
                                cameraDistance = camera
                                transformOrigin = TransformOrigin(fold / this.size.width, 0.5f)
                                val angle = if (out) t * 180f else (1f - t) * 180f
                                rotationY = if (onRight) -angle else angle
                                alpha = if (out) (if (t < 0.5f) 1f else 0f) else (if (t >= 0.5f) 1f else 0f)
                            }
                            .drawWithContent {
                                if (onRight) {
                                    clipRect(fold, 0f, this.size.width, this.size.height) { this@drawWithContent.drawContent() }
                                } else {
                                    clipRect(0f, 0f, fold, this.size.height) { this@drawWithContent.drawContent() }
                                }
                            },
                    ) {
                        // own paper, otherwise the page beneath shows through the text
                        BookScreen(
                            pieces = layout.screens.getOrElse(screen) { emptyList() },
                            style = style,
                            controller = controller,
                            images = images,
                            modifier = Modifier.background(style.background),
                        )
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = 0.38f * sin(t() * Math.PI.toFloat()) }
                                .background(Color.Black),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BookScreen(
    pieces: List<Piece>,
    style: BookStyle,
    controller: BookPageController,
    images: BookImages,
    modifier: Modifier,
    // what a screen reader says for the screen; null for a screen that is only waiting or turning and must not be read
    description: String? = null,
) {
    val density = LocalDensity.current
    val textColor = animatedPageColor(style.text)
    Box(
        modifier.fillMaxSize().semantics {
            if (description != null) contentDescription = description else hideFromAccessibility()
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val mark = controller.marked
            val pad = 6.dp.toPx()
            for (p in pieces) {
                when (p) {
                    is TextPiece -> if (p.turned) {
                        drawTurned(p, pad, textColor.value) { origin -> marks(p, mark, controller, style, origin) }
                    } else {
                        clipRect(p.x - pad, p.y, p.x + p.w + pad, p.y + p.h) {
                            val origin = Offset(p.x, p.y - p.top)
                            marks(p, mark, controller, style, origin)
                            drawText(p.layout, color = textColor.value, topLeft = origin)
                        }
                    }

                    is RulePiece -> drawLine(
                        style.text.copy(alpha = 0.3f),
                        Offset(p.x, p.y),
                        if (p.vertical) Offset(p.x, p.y + p.length) else Offset(p.x + p.length, p.y),
                        strokeWidth = 1.dp.toPx(),
                    )
                    is ImagePiece -> Unit
                }
            }
        }
        for (p in pieces) {
            if (p !is ImagePiece) continue
            val source = remember(p) { p.image.svg?.encodeToByteArray() ?: images.model(p.image.src) } ?: continue
            AsyncImage(
                model = source,
                contentDescription = p.image.alt.ifBlank { null },
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .offset { IntOffset(p.x.roundToInt(), p.y.roundToInt()) }
                    .size(with(density) { p.w.toDp() }, with(density) { p.h.toDp() }),
            )
        }
    }
}

// the picked text and the sentence and word being read aloud, under the text
private fun DrawScope.marks(p: TextPiece, mark: Highlight, controller: BookPageController, style: BookStyle, origin: Offset) {
    for (h in controller.highlights) {
        paint(p, h.from, h.until, h.color, origin, underline = h.noted)
    }
    for (r in controller.found) paint(p, r.first, r.last + 1, style.selection, origin)
    controller.foundNow?.let { paint(p, it.first, it.last + 1, style.word, origin) }
    controller.drawn?.let {
        paint(p, it.first, it.last + 1, style.word, origin, controller.pickSwell, controller.retreating)
    }
    if (mark.active) {
        paint(p, mark.sentenceFrom, mark.sentenceTo, style.selection, origin)
        paint(p, mark.wordFrom, mark.wordTo, style.word, origin)
    }
}

private fun DrawScope.paint(
    p: TextPiece,
    from: Int,
    to: Int,
    color: Color,
    origin: Offset,
    swell: Float = 1f,
    fromEnd: Boolean = false,
    underline: Boolean = false,
) {
    if (from < 0) return
    val a = max(from, p.speechFrom) - p.block.speechStart
    val b = min(to, p.speechTo) - p.block.speechStart
    if (a >= b) return
    val text = p.layout
    if (text.getParagraphDirection(a) == ResolvedTextDirection.Rtl) {
        translate(origin.x, origin.y) { drawPath(text.getPathForRange(a, b), color) }
        return
    }
    // line by line; each line runs to its end including a hyphen the layout added, which the range path leaves out
    val firstLine = text.getLineForOffset(a)
    val lastLine = text.getLineForOffset(b - 1)
    val chars = p.block.text
    translate(origin.x, origin.y) {
        for (line in firstLine..lastLine) {
            val left = if (line == firstLine) text.xAt(line, a, chars) else text.getLineLeft(line)
            val right = if (line == lastLine && b < text.getLineEnd(line, visibleEnd = false)) {
                text.xAt(line, b, chars)
            } else {
                text.getLineRight(line)
            }
            if (right <= left) continue
            // the mark runs out from its first letter to its last, along the line, and is wiped off the same way
            val width = (right - left) * swell.coerceIn(0f, 1f)
            drawRect(
                color,
                topLeft = Offset(if (fromEnd) right - width else left, text.getLineTop(line)),
                size = Size(width, text.getLineBottom(line) - text.getLineTop(line) + 1f),
            )
            if (underline) {
                drawRect(
                    color.copy(alpha = 1f),
                    topLeft = Offset(left, text.getLineBottom(line) - 1f),
                    size = Size(right - left, 2f),
                )
            }
        }
    }
}

private fun Char.stretches() = this == ' ' || this == ' '

// A justified line has its spaces widened, but the layout's position lookups measure the line as if it were not: without
// this a read-aloud marker slips left, and a touch lands on a character further along, by the extra width of every space before it
private class Stretch(val start: Int, val end: Int, val each: Float, val chars: String) {
    fun before(offset: Int): Float {
        var spaces = 0
        for (i in start until minOf(offset, end)) if (chars[i].stretches()) spaces++
        return each * spaces
    }
}

private fun TextLayoutResult.stretchOf(line: Int, chars: String): Stretch? {
    if (layoutInput.style.textAlign != TextAlign.Justify || line >= lineCount - 1) return null
    val start = getLineStart(line)
    var end = getLineEnd(line, visibleEnd = false)
    while (end > start && chars[end - 1] == ' ') end--
    if (end <= start) return null
    var spaces = 0
    for (i in start until end) if (chars[i].stretches()) spaces++
    if (spaces == 0) return null
    val each = (getLineRight(line) - getBoundingBox(end - 1).right) / spaces
    return if (each > 0f) Stretch(start, end, each, chars) else null
}

private fun TextLayoutResult.xAt(line: Int, offset: Int, chars: String): Float =
    getHorizontalPosition(offset, true) + (stretchOf(line, chars)?.before(offset) ?: 0f)

// the character under a touch, as drawn
private fun TextLayoutResult.offsetAt(at: Offset, chars: String): Int {
    val stretch = stretchOf(getLineForVerticalPosition(at.y), chars) ?: return getOffsetForPosition(at)
    var found = stretch.start
    for (i in stretch.start until stretch.end) {
        if (getHorizontalPosition(i, true) + stretch.before(i) > at.x) break
        found = i
    }
    return found
}

// the box of a character as drawn
private fun TextLayoutResult.boxOf(offset: Int, chars: String): Rect {
    val box = getBoundingBox(offset)
    val stretch = stretchOf(getLineForOffset(offset), chars) ?: return box
    val shift = stretch.before(offset)
    val wider = if (offset < stretch.end && chars[offset].stretches()) stretch.each else 0f
    return Rect(box.left + shift, box.top, box.right + shift + wider, box.bottom)
}

private class Hit(val speech: Int, val link: BookLink?)

private fun hit(pieces: List<Piece>?, at: Offset, slop: Float): Hit? {
    if (pieces == null) return null
    for (p in pieces) {
        if (p !is TextPiece) continue
        val local: Offset
        if (p.turned) {
            // the piece is turned: its lines run down the screen, so the reach beyond the text is above and below it
            if (at.x < p.x || at.x > p.x + p.w || at.y < p.y - slop || at.y > p.y + p.h + slop) continue
            val inFrame = frameOf(p, at)
            local = Offset(inFrame.x, inFrame.y + p.top)
        } else {
            if (at.x < p.x - slop || at.x > p.x + p.w + slop || at.y < p.y || at.y > p.y + p.h) continue
            local = Offset(at.x - p.x, at.y - p.y + p.top)
        }
        val chars = p.block.text
        val char = p.layout.offsetAt(local, chars).coerceIn(p.charFrom, max(p.charFrom, p.charTo - 1))
        // only counts when the touch is on its text, not the empty end of the line
        val link = p.block.spans.firstOrNull { it.fmt.link != null && char >= it.start && char < it.end }?.fmt?.link
            ?.takeIf { p.layout.boxOf(char, chars).inflate(slop).contains(local) }
            ?: smallMarkAt(p, local, slop)
        return Hit(p.block.speechStart + char, link)
    }
    return null
}

// a footnote mark is a character or two high up in the line, so a finger lands beside it: the marks near the touch count
// with a wider reach than other text
private fun smallMarkAt(p: TextPiece, local: Offset, slop: Float): BookLink? {
    val reach = slop * 2
    for (span in p.block.spans) {
        val link = span.fmt.link ?: continue
        if (!link.note) continue
        for (i in span.start until minOf(span.end, p.charTo)) {
            if (i < p.charFrom) continue
            if (p.layout.boxOf(i, p.block.text).inflate(reach).contains(local)) return link
        }
    }
    return null
}

private const val IMAGE_SIZE_WAIT_MS = 2_000L
private const val FLING = 900f

// what a screen reader says for one screen of a section: where it is, then the text on it and what the pictures are said to show
@Composable
private fun screenDescription(pieces: List<Piece>, index: Int, count: Int): String {
    val resources = LocalResources.current
    return remember(pieces, index, count, resources) {
        val said = pieces.mapNotNull { piece ->
            when (piece) {
                is TextPiece -> {
                    val text = piece.block.text
                    val from = piece.charFrom.coerceIn(0, text.length)
                    val until = piece.charTo.coerceIn(from, text.length)
                    text.substring(from, until).replace(PICTURE_CHAR, ' ').trim().takeIf { it.isNotEmpty() }
                }

                is ImagePiece -> piece.image.alt.takeIf { it.isNotBlank() }
                    ?.let { resources.getString(R.string.reader_picture_description, it) }

                else -> null
            }
        }
        resources.getString(R.string.reader_book_page_description, index + 1, count, said.joinToString(" "))
    }
}
