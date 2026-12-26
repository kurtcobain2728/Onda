package com.onda.stickers.data.db

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.min

/**
 * Generates the 96x96 PNG tray image WhatsApp requires for each pack (<= 50 KB).
 * Uses the first sticker artwork over the Onda brand gradient, or the brand
 * glyph when the pack is still empty.
 */
object TrayIconFactory {
    const val TRAY_ICON_FILE = "tray_icon.png"
    const val SIZE = 96
    const val MAX_BYTES = 50 * 1024

    fun generate(packDir: File, coverArtPath: String?): File? {
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val background = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                SIZE.toFloat(),
                SIZE.toFloat(),
                intArrayOf(0xFFFF8A3D.toInt(), 0xFFFF4D6A.toInt(), 0xFF7C4DFF.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), background)

        val art = coverArtPath?.let { path ->
            runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
        }
        if (art != null) {
            val box = SIZE - 12f
            val scale = min(box / art.width, box / art.height)
            val width = art.width * scale
            val height = art.height * scale
            val left = (SIZE - width) / 2f
            val top = (SIZE - height) / 2f
            canvas.drawBitmap(
                art,
                null,
                RectF(left, top, left + width, top + height),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
            )
            art.recycle()
        } else {
            drawBrandGlyph(canvas)
        }

        val bytes = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, bytes)
        bitmap.recycle()
        val data = bytes.toByteArray()

        if (!packDir.exists() && !packDir.mkdirs()) return null
        val output = File(packDir, TRAY_ICON_FILE)
        if (data.size > MAX_BYTES) {
            output.delete()
            return null
        }
        output.writeBytes(data)
        return output
    }

    private fun drawBrandGlyph(canvas: Canvas) {
        val size = SIZE.toFloat()
        val barWidth = size * 0.094f * 0.8f
        val gap = size * 0.07f * 0.8f
        val fractions = listOf(0.21f, 0.38f, 0.53f, 0.38f, 0.21f)
        val total = 5 * barWidth + 4 * gap
        var x = (size - total) / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        fractions.forEach { fraction ->
            val barHeight = size * fraction * 0.8f
            canvas.drawRoundRect(
                RectF(x, (size - barHeight) / 2f, x + barWidth, (size + barHeight) / 2f),
                barWidth / 2f,
                barWidth / 2f,
                paint,
            )
            x += barWidth + gap
        }
    }
}
