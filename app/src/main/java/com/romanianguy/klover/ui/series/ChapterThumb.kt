package com.romanianguy.klover.ui.series

import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.BitmapImage
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.romanianguy.klover.data.covers.cachedMangaPageVerdict
import com.romanianguy.klover.data.covers.checkMangaPage
import com.romanianguy.klover.data.downloads.DownloadManager
import com.romanianguy.klover.data.model.ChapterDto
import com.romanianguy.klover.data.model.ContentFormat
import com.romanianguy.klover.data.network.ServerUrls
import com.romanianguy.klover.ui.common.LocalAppSettings
import com.romanianguy.klover.ui.common.PlaceholderCover
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

internal const val THUMB_COVER = -1

// What a chapter row takes its picture from: the chapter's own cover (THUMB_COVER) for a file of its own, the page a part
// starts at for a chapter inside a comic or manga file, or nothing for a book or PDF split into parts, which has no pictures
internal fun thumbnailPage(file: ChapterDto, startPage: Int): Int? = when {
    startPage < 0 -> THUMB_COVER
    ContentFormat.from(file.files.firstOrNull()?.format ?: 0).isPaged -> startPage
    else -> null
}

// a downloaded chapter reads its files, so the rows keep their pictures without a connection
internal fun thumbnailUrl(urls: ServerUrls, downloads: DownloadManager, chapterId: Int, page: Int): String? {
    if (page == THUMB_COVER) {
        return downloads.coverFile(chapterId)?.let { Uri.fromFile(it).toString() } ?: urls.chapterCover(chapterId)
    }
    val local = downloads.pageDir(chapterId)?.let { File(it, "p$page") }?.takeIf { it.isFile && it.length() > 0 }
    return local?.let { Uri.fromFile(it).toString() } ?: urls.readerPage(chapterId, page)
}

private val ThumbWidth = 46.dp
private val ThumbHeight = 69.dp
private const val DECODE_WIDTH = 192
private const val DECODE_HEIGHT = 288

// The picture stands in for the number badge: a bar along the bottom for how far it is read, a check over it once done.
// A picture that fails to load gives the row its badge back. A page of manga panels is shown as the made-up cover with the
// number on it (when that is switched on), and is held back until it has been looked at so it never shows first
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ChapterThumb(
    url: String,
    number: String,
    title: String,
    showNumber: Boolean,
    progress: Float,
    done: Boolean,
    fallback: @Composable () -> Unit,
) {
    var failed by remember(url) { mutableStateOf(false) }
    if (failed) {
        fallback()
        return
    }
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val request = remember(url, context) {
        ImageRequest.Builder(context).data(url).size(DECODE_WIDTH, DECODE_HEIGHT).build()
    }
    var loaded by remember(url) { mutableStateOf(false) }
    val panelsToo = LocalAppSettings.current.mangaPageCovers
    var page by remember(url) { mutableStateOf(cachedMangaPageVerdict(url)) }
    val scope = rememberCoroutineScope()
    val checked = !panelsToo || page != null
    val asPlaceholder = panelsToo && page == true
    val bar by animateFloatAsState(progress.coerceIn(0f, 1f), tween(400), label = "thumb-progress")
    Box(
        Modifier
            .size(ThumbWidth, ThumbHeight)
            .clip(RoundedCornerShape(10.dp))
            .background(scheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onSuccess = { success ->
                loaded = true
                if (panelsToo && page == null) {
                    val bitmap = (success.result.image as? BitmapImage)?.bitmap
                    if (bitmap == null) page = false else scope.launch(Dispatchers.Default) { page = checkMangaPage(url, bitmap) }
                }
            },
            onError = { failed = true },
            modifier = Modifier.fillMaxSize().alpha(if (checked && !asPlaceholder) 1f else 0f),
        )
        if (asPlaceholder) {
            PlaceholderCover(title, Modifier.fillMaxSize(), mark = false)
            // a row that is part read is tinted in nearly the same colour, so the tile gets an edge
            Box(Modifier.fillMaxSize().border(1.dp, scheme.outlineVariant, RoundedCornerShape(10.dp)))
            Text(number, style = MaterialTheme.typography.labelLarge, maxLines = 1, color = scheme.onSurface)
        } else if (!loaded) {
            Text(number, style = MaterialTheme.typography.labelLarge, maxLines = 1, color = scheme.onSurface)
        }
        when {
            done -> {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)))
                Box(
                    Modifier.size(28.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(scheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(16.dp))
                }
            }
            loaded && checked && !asPlaceholder && showNumber -> Text(
                number,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(3.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 4.dp),
            )
        }
        if (!done && bar > 0.01f) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(Color.Black.copy(alpha = 0.45f)),
            ) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(bar).background(scheme.primary))
            }
        }
    }
}
