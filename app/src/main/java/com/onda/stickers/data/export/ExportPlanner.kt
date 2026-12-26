package com.onda.stickers.data.export

import com.onda.stickers.domain.PackKind
import com.onda.stickers.domain.WaRules
import java.util.Locale
import kotlin.math.roundToInt

/** One quality/fps rung of the animated WebP auto-fit ladder. */
data class WebpAttempt(val fps: Int, val quality: Int)

/**
 * Pure export policy shared by the FFmpeg exporter and its unit tests:
 * WhatsApp limits, quality ladders and FFmpeg argument construction.
 */
object ExportPlanner {
    const val STICKER_SIZE = WaRules.STICKER_PX

    /** Highest quality first; each rung shrinks the file. */
    val staticQualityLadder: List<Int> = listOf(85, 75, 65, 55, 45, 35, 25, 15, 8, 4, 1)

    val animatedQualityLadder: List<WebpAttempt> = listOf(
        WebpAttempt(fps = 15, quality = 75),
        WebpAttempt(fps = 12, quality = 55),
        WebpAttempt(fps = 12, quality = 40),
        WebpAttempt(fps = 10, quality = 25),
        WebpAttempt(fps = 10, quality = 15),
        WebpAttempt(fps = 8, quality = 10),
        WebpAttempt(fps = 6, quality = 5),
        WebpAttempt(fps = 4, quality = 3),
    )

    val audioBitrateLadderKbps: List<Int> = listOf(32, 24, 16)

    fun limitBytes(kind: PackKind): Long = when (kind) {
        PackKind.STATIC -> WaRules.STATIC_MAX_KB * 1024L
        PackKind.ANIMATED -> WaRules.ANIMATED_MAX_KB * 1024L
    }

    const val SOUND_LIMIT_BYTES: Long = WaRules.SOUND_MAX_KB * 1024L

    /** Number of frames to emit for a clip at [fps], clamped to the 10 s sticker window. */
    fun frameCount(clipSeconds: Float, fps: Int): Int {
        val clamped = clipSeconds.coerceIn(WaRules.MIN_TRIM_SPAN, WaRules.MAX_CLIP_SECONDS)
        val maxFrames = (WaRules.MAX_CLIP_SECONDS * fps).toInt().coerceAtLeast(1)
        return (clamped * fps).roundToInt().coerceIn(1, maxFrames)
    }

    fun staticWebpArgs(outputPath: String, quality: Int): List<String> = listOf(
        "-f", "rawvideo",
        "-pixel_format", "rgba",
        "-video_size", "${STICKER_SIZE}x$STICKER_SIZE",
        "-framerate", "1",
        "-i", "pipe:0",
        "-frames:v", "1",
        "-an",
        "-c:v", "libwebp",
        "-quality", quality.toString(),
        "-preset", "picture",
        "-f", "webp",
        outputPath,
    )

    fun animatedWebpArgs(outputPath: String, fps: Int, quality: Int): List<String> = listOf(
        "-f", "rawvideo",
        "-pixel_format", "rgba",
        "-video_size", "${STICKER_SIZE}x$STICKER_SIZE",
        "-framerate", fps.toString(),
        "-i", "pipe:0",
        "-an",
        "-c:v", "libwebp_anim",
        "-quality", quality.toString(),
        "-preset", "picture",
        "-loop", "0",
        "-f", "webp",
        outputPath,
    )

    fun opusArgs(
        pcmPath: String,
        sampleRate: Int,
        channels: Int,
        startSeconds: Float,
        durationSeconds: Float,
        bitrateKbps: Int,
        outputPath: String,
    ): List<String> {
        val start = startSeconds.coerceIn(0f, WaRules.MAX_CLIP_SECONDS - 0.1f)
        val duration = durationSeconds.coerceIn(0.1f, WaRules.MAX_CLIP_SECONDS - start)
        return listOf(
            "-f", "s16le",
            "-ar", sampleRate.toString(),
            "-ac", channels.toString(),
            "-ss", String.format(Locale.US, "%.3f", start),
            "-t", String.format(Locale.US, "%.3f", duration),
            "-i", pcmPath,
            "-ac", "1",
            "-af", "loudnorm,aresample=48000:async=1:first_pts=0",
            "-c:a", "libopus",
            "-b:a", "${bitrateKbps}k",
            "-map_metadata", "-1",
            "-f", "ogg",
            outputPath,
        )
    }

    fun isSafeFileName(name: String): Boolean =
        name.length in 1..128 &&
            !name.contains('/') &&
            !name.contains('\\') &&
            !name.contains("..") &&
            name.all { it.code in 33..126 }

    // ------------------------------------------------------------ validation

    fun isValidWebp(bytes: ByteArray, animated: Boolean): Boolean {
        if (bytes.size < 12) return false
        if (ascii(bytes, 0, 4) != "RIFF" || ascii(bytes, 8, 4) != "WEBP") return false
        if (!animated) return true
        return hasWebpChunk(bytes, "ANIM") && hasWebpChunk(bytes, "ANMF")
    }

    /** WhatsApp reads it at offset 28 (after the 27-byte Ogg page header + segment count). */
    fun isValidOpusOgg(bytes: ByteArray): Boolean =
        bytes.size >= 47 && ascii(bytes, 0, 4) == "OggS" && ascii(bytes, 28, 8) == "OpusHead"

    /** Duration from the last Ogg page granule position minus the OpusHead pre-skip (48 kHz units). */
    fun opusDurationSeconds(bytes: ByteArray): Float? {
        if (bytes.size < 47 || ascii(bytes, 0, 4) != "OggS" || ascii(bytes, 28, 8) != "OpusHead") return null
        val preSkip = (bytes[38].toInt() and 0xFF) or ((bytes[39].toInt() and 0xFF) shl 8)
        var offset = 0
        var pages = 0
        var lastGranule = -1L
        while (offset + 27 <= bytes.size && ascii(bytes, offset, 4) == "OggS") {
            val segments = bytes[offset + 26].toInt() and 0xFF
            if (offset + 27 + segments > bytes.size) break
            var bodySize = 0
            for (index in 0 until segments) {
                bodySize += bytes[offset + 27 + index].toInt() and 0xFF
            }
            var granule = 0L
            for (index in 0 until 8) {
                granule = granule or ((bytes[offset + 6 + index].toLong() and 0xFF) shl (8 * index))
            }
            if (granule >= 0L) lastGranule = granule
            pages++
            offset += 27 + segments + bodySize
        }
        if (pages == 0 || lastGranule < 0L) return null
        val samples = (lastGranule - preSkip).coerceAtLeast(0L)
        return samples / 48_000f
    }

    private fun hasWebpChunk(bytes: ByteArray, id: String): Boolean {
        var offset = 12
        while (offset + 8 <= bytes.size) {
            val chunkId = ascii(bytes, offset, 4)
            val size = (bytes[offset + 4].toInt() and 0xFF) or
                ((bytes[offset + 5].toInt() and 0xFF) shl 8) or
                ((bytes[offset + 6].toInt() and 0xFF) shl 16) or
                ((bytes[offset + 7].toInt() and 0xFF) shl 24)
            if (size < 0) return false
            if (chunkId == id) return true
            val next = offset.toLong() + 8L + size + (size and 1)
            if (next > bytes.size) return false
            offset = next.toInt()
        }
        return false
    }

    private fun ascii(bytes: ByteArray, offset: Int, length: Int): String {
        if (offset < 0 || length < 0 || offset + length > bytes.size) return ""
        return String(bytes, offset, length, Charsets.US_ASCII)
    }

    private fun indexOf(haystack: ByteArray, needle: ByteArray): Int {
        if (needle.isEmpty() || needle.size > haystack.size) return -1
        outer@ for (i in 0..haystack.size - needle.size) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }
}
