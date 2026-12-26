package com.onda.stickers.data.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Movie
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.onda.stickers.data.media.AudioPcm
import com.onda.stickers.data.media.MediaFrames
import com.onda.stickers.data.media.MediaImages
import com.onda.stickers.domain.MediaKind
import com.onda.stickers.domain.PackKind
import com.onda.stickers.domain.SoundSource
import com.onda.stickers.domain.StickerDraft
import com.onda.stickers.domain.WaRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlin.math.roundToInt

data class ExportedSticker(
    val artPath: String,
    val soundPath: String?,
    val hasSound: Boolean,
    val soundSeconds: Float?,
)

interface StickerExporter {
    suspend fun export(draft: StickerDraft, stickerId: String): ExportedSticker
}

class ExportException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Step 3 of the backend: FFmpeg (own LGPL build) turns a [StickerDraft] into
 * WhatsApp-ready files:
 *  - photo  -> static WebP, 512x512, <= 100 KB
 *  - video/GIF -> animated WebP (libwebp_anim), 512x512, <= 500 KB, <= 10 s
 *  - optional sound -> Opus in Ogg (libopus, loudnorm, mono, <= 256 KB, <= 10 s)
 *
 * The bundled `libffmpeg.so` executable (built by scripts/ffmpeg/build-ffmpeg.sh)
 * receives raw RGBA frames or PCM through stdin; no media files leave the phone.
 */
class FfmpegStickerExporter(context: Context) : StickerExporter {
    private val appContext = context.applicationContext
    private val renderer = StickerRenderer(appContext)

    override suspend fun export(draft: StickerDraft, stickerId: String): ExportedSticker =
        withContext(Dispatchers.IO) {
            val ffmpeg = resolveFfmpeg()
            val packDir = File(File(appContext.filesDir, "stickers"), safeSegment(draft.packId))
            if (!packDir.exists() && !packDir.mkdirs()) {
                throw ExportException("Could not create sticker directory: ${packDir.absolutePath}")
            }
            val safeStickerId = safeSegment(stickerId)
            val artFile = File(packDir, "$safeStickerId.webp")
            val soundTarget = File(packDir, "${safeStickerId}_sound.opus")
            var soundFile: File? = null
            try {
                when (draft.media.kind) {
                    MediaKind.PHOTO -> encodeStaticPhoto(ffmpeg, draft, artFile)
                    MediaKind.VIDEO, MediaKind.GIF -> {
                        val uri = draft.media.uri ?: throw ExportException("Media URI missing")
                        val durationMs = draft.media.durationMs
                            ?: MediaFrames.durationMs(appContext, uri, draft.media.kind)
                        encodeAnimated(ffmpeg, draft, uri, durationMs, artFile)
                    }
                }
                if (draft.soundEnabled) {
                    soundFile = encodeSound(ffmpeg, draft, soundTarget)
                }
                ExportedSticker(
                    artPath = artFile.absolutePath,
                    soundPath = soundFile?.absolutePath,
                    hasSound = soundFile != null,
                    soundSeconds = if (soundFile != null) {
                        (draft.soundEnd - draft.soundStart).coerceIn(0f, WaRules.MAX_CLIP_SECONDS)
                    } else {
                        null
                    },
                )
            } catch (error: Exception) {
                artFile.delete()
                soundTarget.delete()
                throw if (error is ExportException) {
                    error
                } else {
                    ExportException("Sticker export failed for $stickerId: ${error.message}", error)
                }
            }
        }

    private fun resolveFfmpeg(): File {
        val binary = File(appContext.applicationInfo.nativeLibraryDir, FFMPEG_LIB_NAME)
        if (!binary.isFile) {
            throw ExportException("FFmpeg binary not found at ${binary.absolutePath}")
        }
        if (!binary.canExecute()) {
            throw ExportException("FFmpeg binary is not executable: ${binary.absolutePath}")
        }
        return binary
    }

    // ------------------------------------------------------------ static photo

    private fun encodeStaticPhoto(ffmpeg: File, draft: StickerDraft, outFile: File) {
        val uri = draft.media.uri ?: throw ExportException("Media URI missing")
        val source = MediaImages.decodeSampledBitmap(appContext, uri, 1024)
            ?: throw ExportException("Could not decode photo")
        val frame = renderer.render(source, draft.frameMode, draft.textOverlay, draft.doodle)
        if (frame !== source) source.recycle()
        val rgba = frame.toRgbaBytes()
        frame.recycle()

        var lastSize = 0
        for (quality in ExportPlanner.staticQualityLadder) {
            val tmp = tempFor(outFile)
            tmp.delete()
            val result = FfmpegProcess.run(
                binary = ffmpeg,
                args = ExportPlanner.staticWebpArgs(tmp.absolutePath, quality),
                timeoutMs = 30_000L,
            ) { stdin -> stdin.write(rgba) }
            if (!result.success) {
                tmp.delete()
                throw ExportException("FFmpeg static encode failed: ${result.shortLog()}")
            }
            lastSize = tmp.length().toInt()
            if (lastSize in 1..ExportPlanner.limitBytes(PackKind.STATIC).toInt() &&
                ExportPlanner.isValidWebp(tmp.readBytes(), animated = false)
            ) {
                replaceFile(tmp, outFile)
                return
            }
            tmp.delete()
        }
        throw ExportException("Static sticker exceeds 100 KB after quality ladder (last=${lastSize / 1024} KB)")
    }

    // ---------------------------------------------------------- animated media

    private fun encodeAnimated(
        ffmpeg: File,
        draft: StickerDraft,
        uri: String,
        durationMs: Long?,
        outFile: File,
    ) {
        val kind = draft.media.kind
        val clipSeconds = draft.clipSeconds.coerceIn(WaRules.MIN_TRIM_SPAN, WaRules.MAX_CLIP_SECONDS)
        var lastSize = 0
        for (attempt in ExportPlanner.animatedQualityLadder) {
            val tmp = tempFor(outFile)
            tmp.delete()
            val result = FfmpegProcess.run(
                binary = ffmpeg,
                args = ExportPlanner.animatedWebpArgs(tmp.absolutePath, attempt.fps, attempt.quality),
                timeoutMs = 120_000L,
            ) { stdin ->
                streamFrames(
                    draft = draft,
                    uri = uri,
                    kind = kind,
                    fps = attempt.fps,
                    clipSeconds = clipSeconds,
                    durationMs = durationMs,
                    stdin = stdin,
                )
            }
            if (!result.success) {
                tmp.delete()
                throw ExportException("FFmpeg animated encode failed: ${result.shortLog()}")
            }
            lastSize = tmp.length().toInt()
            if (lastSize in 1..ExportPlanner.limitBytes(PackKind.ANIMATED).toInt() &&
                ExportPlanner.isValidWebp(tmp.readBytes(), animated = true)
            ) {
                replaceFile(tmp, outFile)
                return
            }
            tmp.delete()
        }
        throw ExportException("Animated sticker exceeds 500 KB after ladder (last=${lastSize / 1024} KB)")
    }

    private fun streamFrames(
        draft: StickerDraft,
        uri: String,
        kind: MediaKind,
        fps: Int,
        clipSeconds: Float,
        durationMs: Long?,
        stdin: OutputStream,
    ) {
        val frameCount = ExportPlanner.frameCount(clipSeconds, fps)
        val bytes = ByteArray(ExportPlanner.STICKER_SIZE * ExportPlanner.STICKER_SIZE * 4)
        val buffer = ByteBuffer.wrap(bytes)
        val out = BufferedOutputStream(stdin, 1 shl 16)
        openFrameSource(uri, kind, durationMs).use { source ->
            for (index in 0 until frameCount) {
                val timeMs = draft.clipStart * 1000f + index * 1000f / fps
                val sourceFrame = source.frameAt(timeMs)
                    ?: throw ExportException("Could not read frame $index at ${timeMs.toInt()} ms")
                val rendered = renderer.render(sourceFrame, draft.frameMode, draft.textOverlay, draft.doodle)
                if (rendered !== sourceFrame) sourceFrame.recycle()
                buffer.clear()
                rendered.copyPixelsToBuffer(buffer)
                rendered.recycle()
                out.write(bytes)
            }
            out.flush()
        }
    }

    private fun openFrameSource(uri: String, kind: MediaKind, durationMs: Long?): FrameSource {
        val parsed = Uri.parse(uri)
        return when (kind) {
            MediaKind.GIF -> GifFrameSource(appContext, parsed)
            else -> VideoFrameSource(appContext, parsed, durationMs)
        }
    }

    private interface FrameSource : Closeable {
        fun frameAt(timeMs: Float): Bitmap?
    }

    private class VideoFrameSource(
        context: Context,
        uri: Uri,
        durationMs: Long?,
    ) : FrameSource {
        private val retriever = MediaMetadataRetriever()
        private val duration: Long?

        init {
            retriever.setDataSource(context, uri)
            duration = durationMs ?: retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
        }

        override fun frameAt(timeMs: Float): Bitmap? {
            val requested = timeMs.toLong().coerceAtLeast(0L)
            val clamped = if (duration != null) {
                requested.coerceAtMost((duration - 1L).coerceAtLeast(0L))
            } else {
                requested
            }
            return retriever.getFrameAtTime(
                clamped * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST,
            )
        }

        override fun close() {
            runCatching { retriever.release() }
        }
    }

    @Suppress("DEPRECATION")
    private class GifFrameSource(context: Context, uri: Uri) : FrameSource {
        private val movie: Movie? = context.contentResolver.openInputStream(uri)?.use { stream ->
            Movie.decodeStream(stream)
        }
        private val duration: Int = movie?.duration()?.takeIf { it > 0 } ?: 0

        override fun frameAt(timeMs: Float): Bitmap? {
            val m = movie ?: return null
            val width = m.width()
            val height = m.height()
            if (width <= 0 || height <= 0) return null
            val time = if (duration > 0) {
                (timeMs.toLong().coerceAtLeast(0L) % duration).toInt()
            } else {
                0
            }
            m.setTime(time)
            val maxSide = 1024f
            val scale = min(1f, maxSide / maxOf(width, height).toFloat())
            val bmpWidth = (width * scale).roundToInt().coerceAtLeast(1)
            val bmpHeight = (height * scale).roundToInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(bmpWidth, bmpHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.scale(bmpWidth.toFloat() / width, bmpHeight.toFloat() / height)
            m.draw(canvas, 0f, 0f)
            return bitmap
        }

        override fun close() = Unit
    }

    // ------------------------------------------------------------------- sound

    private suspend fun encodeSound(ffmpeg: File, draft: StickerDraft, outFile: File): File {
        val soundUri = when {
            draft.soundSource == SoundSource.VIDEO_TRACK && draft.media.kind == MediaKind.VIDEO ->
                draft.media.uri
            else -> draft.audioUri
        } ?: throw ExportException("No audio source selected")

        val start = draft.soundStart.coerceIn(0f, WaRules.MAX_CLIP_SECONDS - 0.1f)
        val seconds = (draft.soundEnd - draft.soundStart)
            .coerceIn(0.1f, WaRules.MAX_CLIP_SECONDS - start)

        val pcmFile = File(appContext.cacheDir, "onda_pcm_${System.nanoTime()}.pcm")
        try {
            val info = AudioPcm.decodeFirstSeconds(
                context = appContext,
                uri = soundUri,
                outFile = pcmFile,
                maxSeconds = WaRules.MAX_CLIP_SECONDS,
            ) ?: throw ExportException("Audio source has no decodable track")

            var lastSize = 0
            for (kbps in ExportPlanner.audioBitrateLadderKbps) {
                val tmp = tempFor(outFile)
                tmp.delete()
                val result = FfmpegProcess.run(
                    binary = ffmpeg,
                    args = ExportPlanner.opusArgs(
                        pcmPath = info.file.absolutePath,
                        sampleRate = info.sampleRate,
                        channels = info.channels,
                        startSeconds = start,
                        durationSeconds = seconds,
                        bitrateKbps = kbps,
                        outputPath = tmp.absolutePath,
                    ),
                    timeoutMs = 60_000L,
                )
                if (!result.success) {
                    tmp.delete()
                    throw ExportException("FFmpeg audio encode failed: ${result.shortLog()}")
                }
                lastSize = tmp.length().toInt()
                if (lastSize in 1..ExportPlanner.SOUND_LIMIT_BYTES.toInt()) {
                    val bytes = tmp.readBytes()
                    val duration = ExportPlanner.opusDurationSeconds(bytes)
                    if (ExportPlanner.isValidOpusOgg(bytes) &&
                        duration != null &&
                        duration in 0.05f..10.15f
                    ) {
                        replaceFile(tmp, outFile)
                        return outFile
                    }
                }
                tmp.delete()
            }
            throw ExportException("Sound exceeds 256 KB after ladder (last=${lastSize / 1024} KB)")
        } finally {
            pcmFile.delete()
        }
    }

    // ------------------------------------------------------------------ helpers

    private fun tempFor(outFile: File): File = File(outFile.parentFile, outFile.name + ".tmp")

    private fun replaceFile(tmp: File, outFile: File) {
        if (outFile.exists()) outFile.delete()
        if (!tmp.renameTo(outFile)) {
            tmp.copyTo(outFile, overwrite = true)
            tmp.delete()
        }
    }

    private fun safeSegment(raw: String): String {
        val cleaned = raw.replace(Regex("[^A-Za-z0-9._-]"), "_").replace("..", "_").take(64)
        return cleaned.ifEmpty { "item" }
    }

    private fun Bitmap.toRgbaBytes(): ByteArray {
        val buffer = ByteBuffer.allocate(byteCount)
        copyPixelsToBuffer(buffer)
        return buffer.array()
    }

    private companion object {
        const val FFMPEG_LIB_NAME = "libffmpeg.so"
    }
}

/** Runs the bundled FFmpeg executable, captures its log and feeds optional stdin. */
internal object FfmpegProcess {
    data class Result(val exitCode: Int, val log: String) {
        val success: Boolean get() = exitCode == 0
        fun shortLog(): String = log.trim().takeLast(400).ifEmpty { "exit code $exitCode" }
    }

    fun run(
        binary: File,
        args: List<String>,
        timeoutMs: Long,
        feed: ((OutputStream) -> Unit)? = null,
    ): Result {
        val command = buildList {
            add(binary.absolutePath)
            addAll(listOf("-hide_banner", "-nostdin", "-loglevel", "error", "-y"))
            addAll(args)
        }
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        val logBuilder = StringBuilder()
        val reader = Thread {
            runCatching {
                process.inputStream.bufferedReader().use { reader ->
                    reader.forEachLine {
                        synchronized(logBuilder) {
                            if (logBuilder.length < 16_000) logBuilder.appendLine(it)
                        }
                    }
                }
            }
        }.apply {
            isDaemon = true
            name = "ffmpeg-log"
            start()
        }
        try {
            if (feed != null) {
                process.outputStream.use { stdin ->
                    feed(stdin)
                    stdin.flush()
                }
            } else {
                process.outputStream.close()
            }
        } catch (error: Exception) {
            runCatching { process.destroyForcibly() }
            runCatching { process.waitFor(2, TimeUnit.SECONDS) }
            reader.join(1_000)
            return Result(-1, "stdin error: ${error.message}\n${logBuilder}")
        }

        val finished = runCatching { process.waitFor(timeoutMs, TimeUnit.MILLISECONDS) }.getOrDefault(false)
        if (!finished) {
            runCatching { process.destroyForcibly() }
            runCatching { process.waitFor(2, TimeUnit.SECONDS) }
            reader.join(1_000)
            return Result(-1, "FFmpeg timed out after ${timeoutMs} ms\n${logBuilder}")
        }
        runCatching { reader.join(2_000) }
        return Result(process.exitValue(), logBuilder.toString())
    }
}
