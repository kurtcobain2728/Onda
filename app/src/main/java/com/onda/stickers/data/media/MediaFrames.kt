package com.onda.stickers.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Movie
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.onda.stickers.domain.MediaKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Extracts real frames from photos, videos and GIFs for the editor preview,
 * filmstrip and (later) the export engine.
 */
object MediaFrames {
    suspend fun frame(
        context: Context,
        uri: String,
        kind: MediaKind,
        timeMs: Long,
        sizePx: Int = 512,
    ): Bitmap? = withContext(Dispatchers.IO) {
        runCatching { frameBlocking(context, uri, kind, timeMs, sizePx) }.getOrNull()
    }

    internal fun frameBlocking(
        context: Context,
        uri: String,
        kind: MediaKind,
        timeMs: Long,
        sizePx: Int,
    ): Bitmap? = when (kind) {
        MediaKind.PHOTO -> MediaImages.decodeSampledBitmap(context, uri, sizePx)
        MediaKind.VIDEO -> videoFrame(context, Uri.parse(uri), timeMs, sizePx)
        MediaKind.GIF -> gifFrame(context, Uri.parse(uri), timeMs, sizePx)
    }

    fun videoFrame(context: Context, uri: Uri, timeMs: Long, sizePx: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val raw = retriever.getFrameAtTime(
                timeMs.coerceAtLeast(0L) * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
            )
            raw?.let { scaleToMax(it, sizePx) }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun durationMs(context: Context, uri: String, kind: MediaKind): Long? =
        withContext(Dispatchers.IO) {
            runCatching {
                when (kind) {
                    MediaKind.GIF -> gifDurationMs(context, Uri.parse(uri))
                    MediaKind.VIDEO -> videoDurationMs(context, Uri.parse(uri))
                    MediaKind.PHOTO -> null
                }
            }.getOrNull()
        }

    fun videoDurationMs(context: Context, uri: Uri): Long? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    @Suppress("DEPRECATION")
    private fun gifMovie(context: Context, uri: Uri): Movie? =
        context.contentResolver.openInputStream(uri)?.use { stream ->
            Movie.decodeStream(stream)
        }

    @Suppress("DEPRECATION")
    fun gifDurationMs(context: Context, uri: Uri): Long? =
        gifMovie(context, uri)?.duration()?.takeIf { it > 0 }?.toLong()

    @Suppress("DEPRECATION")
    fun gifFrame(context: Context, uri: Uri, timeMs: Long, sizePx: Int): Bitmap? {
        val movie = gifMovie(context, uri) ?: return null
        val duration = movie.duration()
        if (duration <= 0) return null
        movie.setTime((timeMs.coerceAtLeast(0L) % duration).toInt())
        return drawGifFrame(movie, sizePx)
    }

    /**
     * Frames for the 0..10 s filmstrip (evenly spaced), painted at [sizePx].
     * Videos use one MediaMetadataRetriever and GIFs one Movie decoding pass.
     */
    suspend fun filmstrip(
        context: Context,
        uri: String,
        kind: MediaKind,
        durationMs: Long?,
        count: Int = 6,
        sizePx: Int = 160,
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        runCatching { filmstripBlocking(context, uri, kind, durationMs, count, sizePx) }
            .getOrDefault(emptyList())
    }

    private fun filmstripBlocking(
        context: Context,
        uri: String,
        kind: MediaKind,
        durationMs: Long?,
        count: Int,
        sizePx: Int,
    ): List<Bitmap> {
        if (count <= 0) return emptyList()
        val parsed = Uri.parse(uri)
        when (kind) {
            MediaKind.PHOTO -> return emptyList()
            MediaKind.VIDEO -> {
                val duration = (durationMs ?: videoDurationMs(context, parsed)) ?: return emptyList()
                val window = min(duration.coerceAtLeast(1L), 10_000L)
                val retriever = MediaMetadataRetriever()
                return try {
                    retriever.setDataSource(context, parsed)
                    (0 until count).mapNotNull { index ->
                        val t = if (count == 1) 0L else window * index / (count - 1)
                        val raw = retriever.getFrameAtTime(
                            (t.coerceAtMost(duration - 1L)).coerceAtLeast(0L) * 1000L,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        )
                        raw?.let { scaleToMax(it, sizePx) }
                    }
                } catch (_: Exception) {
                    emptyList()
                } finally {
                    runCatching { retriever.release() }
                }
            }
            MediaKind.GIF -> {
                val duration = (durationMs ?: gifDurationMs(context, parsed)) ?: return emptyList()
                val window = min(duration.coerceAtLeast(1L), 10_000L)
                @Suppress("DEPRECATION")
                val movie = gifMovie(context, parsed) ?: return emptyList()
                val gifDuration = movie.duration().coerceAtLeast(1)
                return (0 until count).mapNotNull { index ->
                    val t = if (count == 1) 0L else window * index / (count - 1)
                    movie.setTime((t.coerceAtMost((window - 1L).coerceAtLeast(0L)) % gifDuration).toInt())
                    drawGifFrame(movie, sizePx)
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun drawGifFrame(movie: Movie, sizePx: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        if (movie.width() <= 0 || movie.height() <= 0) return bitmap
        val canvas = Canvas(bitmap)
        val scale = min(sizePx.toFloat() / movie.width(), sizePx.toFloat() / movie.height())
        val dx = (sizePx - movie.width() * scale) / 2f
        val dy = (sizePx - movie.height() * scale) / 2f
        canvas.save()
        canvas.translate(dx, dy)
        canvas.scale(scale, scale)
        movie.draw(canvas, 0f, 0f)
        canvas.restore()
        return bitmap
    }

    /** Scales down keeping aspect ratio; the largest side becomes at most [maxPx]. */
    internal fun scaleToMax(bitmap: Bitmap, maxPx: Int): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxPx) return bitmap
        val scale = maxPx.toFloat() / largest
        val width = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val height = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, width, height, true)
        if (scaled != bitmap) bitmap.recycle()
        return scaled
    }
}
