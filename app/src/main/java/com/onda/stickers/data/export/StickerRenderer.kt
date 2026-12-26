package com.onda.stickers.data.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import com.onda.stickers.R
import com.onda.stickers.domain.FrameMode
import kotlin.math.max
import kotlin.math.min

/**
 * Bakes the editor choices into the final 512x512 sticker artwork:
 * frame mode (Fit / Fill / Cutout placeholder), doodle and text overlay.
 */
class StickerRenderer(context: Context) {
    private val appContext = context.applicationContext
    private val displayTypeface: Typeface? by lazy {
        runCatching { ResourcesCompat.getFont(appContext, R.font.fredoka) }.getOrNull()
    }

    fun render(
        source: Bitmap,
        frameMode: FrameMode,
        textOverlay: String?,
        doodle: Boolean,
    ): Bitmap {
        val size = ExportPlanner.STICKER_SIZE
        val target = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(target)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val srcW = source.width.toFloat()
        val srcH = source.height.toFloat()
        if (srcW <= 0f || srcH <= 0f) return target

        val scale = when (frameMode) {
            FrameMode.FILL -> max(size / srcW, size / srcH)
            FrameMode.FIT, FrameMode.CUTOUT -> min(size / srcW, size / srcH)
        }
        val dstW = srcW * scale
        val dstH = srcH * scale
        val left = (size - dstW) / 2f
        val top = (size - dstH) / 2f

        canvas.save()
        if (frameMode == FrameMode.FILL) {
            canvas.clipRect(0f, 0f, size.toFloat(), size.toFloat())
        }
        canvas.drawBitmap(source, null, RectF(left, top, left + dstW, top + dstH), paint)
        canvas.restore()

        if (doodle) drawDoodle(canvas, size.toFloat())
        if (!textOverlay.isNullOrBlank()) drawTextOverlay(canvas, textOverlay.trim(), size.toFloat())
        return target
    }

    private fun drawDoodle(canvas: Canvas, size: Float) {
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFF5C39.toInt()
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        ink.strokeWidth = 5f / 244f * size
        val path = Path().apply {
            moveTo(0.62f * size, 0.34f * size)
            cubicTo(0.72f * size, 0.18f * size, 0.86f * size, 0.20f * size, 0.88f * size, 0.32f * size)
            cubicTo(0.90f * size, 0.44f * size, 0.76f * size, 0.48f * size, 0.70f * size, 0.38f * size)
        }
        canvas.drawPath(path, ink)
        val cx = 0.55f * size
        val cy = 0.20f * size
        val radius = 0.035f * size
        ink.strokeWidth = 4f / 244f * size
        canvas.drawLine(cx - radius, cy, cx + radius, cy, ink)
        canvas.drawLine(cx, cy - radius, cx, cy + radius, ink)
    }

    private fun drawTextOverlay(canvas: Canvas, text: String, size: Float) {
        val textSize = 20f / 244f * size
        val typeface = displayTypeface ?: Typeface.DEFAULT_BOLD
        val maxWidth = (size - 2f * 46f).toInt().coerceAtLeast(64)
        val stroke = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.textSize = textSize
            this.typeface = typeface
            color = 0xFF17131F.toInt()
            textAlign = Paint.Align.CENTER
            style = Paint.Style.STROKE
            strokeWidth = 6f / 244f * size
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        val fill = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.textSize = textSize
            this.typeface = typeface
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
        }
        fun layout(paint: TextPaint): StaticLayout =
            StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(2)
                .setEllipsize(TextUtils.TruncateAt.END)
                .setIncludePad(false)
                .build()

        val strokeLayout = layout(stroke)
        val fillLayout = layout(fill)
        val bottomMargin = 42f / 244f * size
        val y = size - bottomMargin - fillLayout.height
        canvas.save()
        canvas.translate((size - maxWidth) / 2f, y)
        strokeLayout.draw(canvas)
        fillLayout.draw(canvas)
        canvas.restore()
    }
}
