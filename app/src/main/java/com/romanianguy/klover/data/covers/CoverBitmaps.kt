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

// a series cover as a plain bitmap, for the places that cannot draw an image from the network: widgets and notifications
class CoverBitmaps(private val context: Context, private val urls: ServerUrls) {
    suspend fun series(seriesId: Int, width: Int, height: Int): Bitmap? {
        val url = urls.seriesCover(seriesId) ?: return null
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(Size(width, height))
            .allowHardware(false)
            .build()
        val result = runCatching { SingletonImageLoader.get(context).execute(request) }.getOrNull()
        return (result as? SuccessResult)?.image?.let { runCatching { it.toBitmap() }.getOrNull() }
    }
}
