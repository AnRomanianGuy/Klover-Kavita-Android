package com.romanianguy.klover.ui.reader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.createBitmap
import com.romanianguy.klover.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import java.io.Closeable
import java.io.File
import java.util.concurrent.ConcurrentHashMap

private const val RENDER_WIDTH = 1500

private const val SETTLE_MILLIS = 140L
private const val FIRST_SETTLE_MILLIS = 40L

// no rendered page is taller than this: a long-strip PDF page would otherwise ask for a bitmap of hundreds of
// megabytes
private const val RENDER_MAX_HEIGHT = 6000

internal fun pdfRenderSize(pageWidth: Int, pageHeight: Int): Pair<Int, Int> {
    val w = pageWidth.coerceAtLeast(1)
    val h = pageHeight.coerceAtLeast(1)
    val height = RENDER_WIDTH.toLong() * h / w
    if (height <= RENDER_MAX_HEIGHT) return RENDER_WIDTH to height.toInt().coerceAtLeast(1)
    val width = (RENDER_WIDTH.toLong() * RENDER_MAX_HEIGHT / height).toInt().coerceAtLeast(1)
    return width to RENDER_MAX_HEIGHT
}

internal const val SHARP_FROM = 1.15f

internal class TileSpec(
    val area: Rect,
    val points: Rect,
    val pixels: IntSize,
)

// [image] is the page picture and [view] the part of the zoomed area that is on screen, both in the area's
// coordinates; the zoom turns the area around [center] by [scale] and moves it by [offset]. A bit more than the visible
// part is taken, so a small pan stays sharp
internal fun tileSpec(
    image: Rect,
    pageSize: Size,
    view: Rect,
    center: Offset,
    scale: Float,
    offset: Offset,
    margin: Float = 0.1f,
    maxPixels: Long = 16_000_000L,
    // where the shown part of the page starts in the page, in points, when the page is drawn trimmed
    origin: Offset = Offset.Zero,
): TileSpec? {
    if (scale < SHARP_FROM || image.width < 1f || image.height < 1f) return null
    fun toArea(p: Offset) = center + (p - center - offset) / scale
    val a = toArea(view.topLeft)
    val b = toArea(view.bottomRight)
    val mx = (b.x - a.x) * margin
    val my = (b.y - a.y) * margin
    val tile = Rect(a.x - mx, a.y - my, b.x + mx, b.y + my).intersect(image)
    if (tile.width < 1f || tile.height < 1f) return null
    var w = tile.width * scale
    var h = tile.height * scale
    if (w * h > maxPixels) {
        val shrink = sqrt(maxPixels / (w * h))
        w *= shrink
        h *= shrink
    }
    val points = Rect(
        origin.x + (tile.left - image.left) / image.width * pageSize.width,
        origin.y + (tile.top - image.top) / image.height * pageSize.height,
        origin.x + (tile.right - image.left) / image.width * pageSize.width,
        origin.y + (tile.bottom - image.top) / image.height * pageSize.height,
    )
    return TileSpec(tile, points, IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)))
}

// the trimmed part of a soft picture in whole pixels; the picture and the sharp tile both cut at these edges
internal fun roundedCrop(scan: PageScan, width: Int, height: Int): IntRect {
    val left = (scan.left * width).roundToInt().coerceIn(0, width - 1)
    val top = (scan.top * height).roundToInt().coerceIn(0, height - 1)
    val right = (scan.right * width).roundToInt().coerceIn(left + 1, width)
    val bottom = (scan.bottom * height).roundToInt().coerceIn(top + 1, height)
    return IntRect(left, top, right, bottom)
}

// what part of a page of [full] points is on show, as its size and where it starts, when the soft picture of
// [softSize] pixels is cut to [crop]
internal fun shownPart(full: IntSize, crop: IntRect?, softSize: IntSize): Pair<Size, Offset> {
    if (crop == null || softSize.width < 1 || softSize.height < 1) return Size(full.width.toFloat(), full.height.toFloat()) to Offset.Zero
    val w = softSize.width.toFloat()
    val h = softSize.height.toFloat()
    val size = Size(full.width * crop.width / w, full.height * crop.height / h)
    return size to Offset(full.width * crop.left / w, full.height * crop.top / h)
}

private class Tile(val bitmap: Bitmap, val area: Rect)

// PdfRenderer allows one open page at a time and isn't thread-safe, hence the mutex
class PdfPageSource private constructor(
    private val descriptor: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
    private val pageSizes: List<IntSize>,
) : PageSource, Closeable {
    override val pageCount: Int get() = pageSizes.size

    override fun isWide(page: Int): Boolean = pageSizes.getOrNull(page)?.let { it.width > it.height } ?: false

    override fun aspectRatio(page: Int): Float? =
        pageSizes.getOrNull(page)?.takeIf { it.width > 0 && it.height > 0 }?.let { it.width.toFloat() / it.height }

    private val lock = Mutex()

    @Volatile
    private var closed = false
    private val closing = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cache = object : LruCache<Int, Bitmap>((Runtime.getRuntime().maxMemory() / 6).toInt()) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
    }

    // where the content of a page lies, found once from the soft picture and kept for as long as the file is open
    private val scans = ConcurrentHashMap<Int, PageScan>()

    private suspend fun scanOf(page: Int, bitmap: Bitmap): PageScan = scans[page] ?: withContext(Dispatchers.Default) {
        val (luma, w, h) = bitmap.grayGrid()
        scanPage(luma, w, h)
    }.also { scans[page] = it }

    @Composable
    override fun Page(page: Int, alignment: Alignment, modifier: Modifier) = PdfPage(page, alignment, modifier, strip = false)

    // a strip shows the whole page at its own shape, like the picture pages do: no trimming, no stretched tones
    @Composable
    override fun StripPage(page: Int, modifier: Modifier) =
        PdfPage(page, Alignment.Center, modifier.aspectRatio(aspectRatio(page) ?: DEFAULT_PAGE_RATIO), strip = true)

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    private fun PdfPage(page: Int, alignment: Alignment, modifier: Modifier, strip: Boolean) {
        var bitmap by remember(page) { mutableStateOf(cache[page]) }
        LaunchedEffect(page) { if (bitmap == null) bitmap = render(page) }
        var box by remember { mutableStateOf(IntSize.Zero) }
        val look = LocalImageTreatment.current
        var scan by remember(page) { mutableStateOf(scans[page]) }
        val wanted = !strip && (look.trim || look.auto)
        LaunchedEffect(page, bitmap, wanted) {
            val soft = bitmap
            if (wanted && soft != null && scan == null) scan = scanOf(page, soft)
        }
        // trimmed: only the part of the page with content is shown, so the margins are gone
        val trim = if (!strip && look.trim) scan?.takeIf { it.trims } else null
        val filter = look.filter(if (strip) null else scan)
        val current = bitmap
        val softSize = current?.let { IntSize(it.width, it.height) } ?: IntSize.Zero
        val crop = if (trim != null && current != null) roundedCrop(trim, softSize.width, softSize.height) else null

        Box(modifier.onSizeChanged { box = it }, contentAlignment = Alignment.Center) {
            bitmap?.let { soft ->
                val picture = remember(soft, crop) {
                    val image = soft.asImageBitmap()
                    if (crop == null) {
                        BitmapPainter(image)
                    } else {
                        BitmapPainter(image, IntOffset(crop.left, crop.top), IntSize(crop.width, crop.height))
                    }
                }
                Image(
                    painter = picture,
                    contentDescription = stringResource(R.string.reader_page_description, page + 1, pageCount),
                    contentScale = ContentScale.Fit,
                    alignment = alignment,
                    colorFilter = filter,
                    modifier = Modifier.fillMaxSize(),
                )
            } ?: LoadingIndicator()
            val zoom = LocalPageZoom.current
            if (zoom != null && bitmap != null) SharpPart(page, alignment, box, zoom, crop, softSize, filter)
        }
    }

    // while zoomed in, the visible part of the page is rendered again at screen resolution and drawn over the soft one;
    // it is anchored to the page, so it stays in place while zooming and panning until a new one replaces it
    @OptIn(FlowPreview::class)
    @Composable
    private fun SharpPart(
        page: Int,
        alignment: Alignment,
        box: IntSize,
        zoom: PageZoom,
        crop: IntRect?,
        softSize: IntSize,
        filter: ColorFilter?,
    ) {
        var tile by remember(page, crop) { mutableStateOf<Tile?>(null) }
        val state = zoom.state
        LaunchedEffect(page, box, crop) {
            val full = pageSizes.getOrNull(page) ?: return@LaunchedEffect
            if (box.width < 1 || box.height < 1 || full.width < 1 || full.height < 1) return@LaunchedEffect
            // the part of the page on show, in points: all of it, or what is left after trimming
            val (shownPoints, start) = shownPart(full, crop, softSize)
            val fit = min(box.width.toFloat() / shownPoints.width, box.height.toFloat() / shownPoints.height)
            val shown = IntSize((shownPoints.width * fit).roundToInt(), (shownPoints.height * fit).roundToInt())
            val at = alignment.align(shown, box, LayoutDirection.Ltr)
            snapshotFlow {
                val origin = zoom.origin()
                val image = Rect(origin + Offset(at.x.toFloat(), at.y.toFloat()), Size(shown.width.toFloat(), shown.height.toFloat()))
                val view = state.region ?: Rect(Offset.Zero, Size(state.size.width.toFloat(), state.size.height.toFloat()))
                tileSpec(image, shownPoints, view, state.bounds.center, state.scale, state.offset, origin = start)
            }
                .distinctUntilChanged { a, b -> a?.area == b?.area && a?.pixels == b?.pixels }
                // nothing sharp on the page yet: the soft one shows until this arrives, so do not wait long
                .debounce { if (tile == null) FIRST_SETTLE_MILLIS else SETTLE_MILLIS }
                .collectLatest { spec ->
                    if (spec == null) {
                        tile = null
                    } else {
                        val rendered = renderPart(page, spec)
                        if (rendered != null) tile = Tile(rendered, spec.area.translate(-zoom.origin()))
                    }
                }
        }
        tile?.let { t ->
            Canvas(Modifier.fillMaxSize()) {
                drawImage(
                    t.bitmap.asImageBitmap(),
                    dstOffset = IntOffset(t.area.left.roundToInt(), t.area.top.roundToInt()),
                    dstSize = IntSize(t.area.width.roundToInt(), t.area.height.roundToInt()),
                    colorFilter = filter,
                )
            }
        }
    }

    private suspend fun renderPart(page: Int, spec: TileSpec): Bitmap? = withContext(Dispatchers.Default) {
        lock.withLock {
            if (closed || page !in 0 until pageCount) return@withLock null
            val target = try {
                createBitmap(spec.pixels.width, spec.pixels.height)
            } catch (e: OutOfMemoryError) {
                return@withLock null
            }
            target.eraseColor(Color.WHITE)
            // a page the renderer cannot draw is a page that did not load, not a crash
            try {
                renderer.openPage(page).use { pdfPage ->
                    val sx = spec.pixels.width / spec.points.width
                    val sy = spec.pixels.height / spec.points.height
                    val matrix = Matrix().apply {
                        setScale(sx, sy)
                        postTranslate(-spec.points.left * sx, -spec.points.top * sy)
                    }
                    pdfPage.render(target, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }
                target
            } catch (e: RuntimeException) {
                null
            }
        }
    }

    override suspend fun prefetch(context: Context, page: Int) {
        if (page in 0 until pageCount && cache[page] == null) runCatching { render(page) }
    }

    private suspend fun render(page: Int): Bitmap? = withContext(Dispatchers.Default) {
        cache[page]?.let { return@withContext it }
        val bitmap = lock.withLock {
            cache[page]?.let { return@withLock it }
            if (closed || page !in 0 until pageCount) return@withLock null
            try {
                renderer.openPage(page).use { pdfPage ->
                    val (width, height) = pdfRenderSize(pdfPage.width, pdfPage.height)
                    // a page that still does not fit in memory is shown as a page that did not load, not as a crash
                    val target = try {
                        createBitmap(width, height)
                    } catch (e: OutOfMemoryError) {
                        return@use null
                    }
                    target.also {
                        it.eraseColor(Color.WHITE) // PDFs have no background of their own
                        pdfPage.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            } catch (e: RuntimeException) {
                null
            }
        }
        bitmap?.also { cache.put(page, it) }
    }

    // the renderer cannot close while a page is open, so this waits for a page that is being drawn
    override fun close() {
        closed = true
        cache.evictAll()
        closing.launch {
            lock.withLock {
                runCatching { renderer.close() }
                runCatching { descriptor.close() }
            }
        }
    }

    companion object {
        suspend fun open(file: File): PdfPageSource = withContext(Dispatchers.IO) {
            val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            try {
                val renderer = PdfRenderer(descriptor)
                val sizes = List(renderer.pageCount) { index ->
                    renderer.openPage(index).use { IntSize(it.width, it.height) }
                }
                PdfPageSource(descriptor, renderer, sizes)
            } catch (e: Exception) {
                descriptor.close()
                throw e
            }
        }
    }
}
