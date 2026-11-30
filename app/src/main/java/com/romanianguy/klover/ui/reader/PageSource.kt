package com.romanianguy.klover.ui.reader

import android.content.Context
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset

@Stable
interface PageSource {
    val pageCount: Int

    fun isWide(page: Int): Boolean

    @Composable
    fun Page(page: Int, alignment: Alignment, modifier: Modifier)

    fun aspectRatio(page: Int): Float? = null

    @Composable
    fun StripPage(page: Int, modifier: Modifier) {
        Page(page, Alignment.Center, modifier.aspectRatio(aspectRatio(page) ?: DEFAULT_PAGE_RATIO))
    }

    suspend fun prefetch(context: Context, page: Int)

    // the panels of a page as it is drawn with [look], in reading order; null when the source cannot tell or the page is one panel
    suspend fun panels(context: Context, page: Int, look: ImageTreatment, rtl: Boolean): PagePanels? = null
}

internal const val DEFAULT_PAGE_RATIO = 0.7f

// the zoom a page sits in and where the page starts inside the zoomed area, so a page can draw a sharper picture of the
// part that is on screen
internal class PageZoom(val state: ZoomState, val origin: () -> Offset)

internal val LocalPageZoom = compositionLocalOf<PageZoom?> { null }
