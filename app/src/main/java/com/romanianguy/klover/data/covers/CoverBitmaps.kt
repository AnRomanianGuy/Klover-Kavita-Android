package com.romanianguy.klover.data.covers

import android.content.Context
import android.graphics.Bitmap
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import com.romanianguy.klover.data.network.ServerUrls

private const val SAMPLE_WIDTH = 64
private const val SAMPLE_HEIGHT = 96

// a cover as a plain bitmap, for the places that cannot draw an image from the network: widgets and notifications, and the
// look at what a cover is
class CoverBitmaps(private val context: Context, private val urls: ServerUrls) {
    suspend fun series(seriesId: Int, width: Int, height: Int): Bitmap? = load(urls.seriesCover(seriesId), width, height)

    // whether a volume's cover is only a black and white page of the manga; null when it could not be looked at
    suspend fun volumeIsBlackAndWhitePage(volumeId: Int): Boolean? {
        val bitmap = load(urls.volumeCover(volumeId), SAMPLE_WIDTH, SAMPLE_HEIGHT) ?: return null
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return looksLikeBlackAndWhitePage(pixels)
    }

    private suspend fun load(url: String?, width: Int, height: Int): Bitmap? {
        url ?: return null
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(Size(width, height))
            .allowHardware(false)
            .build()
        val result = runCatching { SingletonImageLoader.get(context).execute(request) }.getOrNull()
        return (result as? SuccessResult)?.image?.let { runCatching { it.toBitmap() }.getOrNull() }
    }
}
