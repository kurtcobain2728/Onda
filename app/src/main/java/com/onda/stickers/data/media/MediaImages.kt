package com.onda.stickers.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Loads real thumbnails/frames from MediaStore content URIs. */
object MediaImages {
    suspend fun thumbnail(
        context: Context,
        uri: String,
        sizePx: Int = DEFAULT_THUMB_PX,
    ): Bitmap? = withContext(Dispatchers.IO) {
        runCatching { loadThumbnailBlocking(context, uri, sizePx) }.getOrNull()
    }

    suspend fun picture(
        context: Context,
        uri: String,
        sizePx: Int = DEFAULT_FRAME_PX,
    ): Bitmap? = withContext(Dispatchers.IO) {
        runCatching { decodeSampledBitmap(context, uri, sizePx) }.getOrNull()
    }

    internal fun loadThumbnailBlocking(context: Context, uri: String, sizePx: Int): Bitmap? {
        val parsed = Uri.parse(uri)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val thumb = context.contentResolver.loadThumbnail(parsed, Size(sizePx, sizePx), null)
            if (thumb != null) return thumb
        }
        if (parsed.toString().contains("/video/")) {
            return MediaFrames.videoFrame(context, parsed, timeMs = 0L, sizePx = sizePx)
        }
        return decodeSampledBitmap(context, uri, sizePx)
    }

    internal fun decodeSampledBitmap(context: Context, uri: String, sizePx: Int): Bitmap? {
        val parsed = Uri.parse(uri)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(parsed)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = MediaSizing.sampleSizeFor(bounds.outWidth, bounds.outHeight, sizePx)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return context.contentResolver.openInputStream(parsed)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }
    }

    const val DEFAULT_THUMB_PX = 320
    const val DEFAULT_FRAME_PX = 512
}
