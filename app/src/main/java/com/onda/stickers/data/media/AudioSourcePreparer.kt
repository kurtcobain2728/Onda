package com.onda.stickers.data.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import com.onda.stickers.domain.MediaKind
import com.onda.stickers.domain.SoundSource
import com.onda.stickers.domain.StickerDraft
import java.io.File
import java.nio.ByteBuffer

/**
 * Prepares a plain cache file FFmpeg can read for the sound of a draft:
 *  - video track: remuxes the compressed audio track to M4A with MediaMuxer (no decode),
 *  - picked audio file: copies the document stream to cache,
 *  - fallback if remuxing fails: copies the whole source (FFmpeg with -vn ignores video).
 */
object AudioSourcePreparer {
    fun prepare(context: Context, draft: StickerDraft): File? {
        val appContext = context.applicationContext
        val uriString = when {
            draft.soundSource == SoundSource.VIDEO_TRACK && draft.media.kind == MediaKind.VIDEO ->
                draft.media.uri
            else -> draft.audioUri
        } ?: return null
        val stamp = System.nanoTime()
        if (draft.soundSource == SoundSource.VIDEO_TRACK && draft.media.kind == MediaKind.VIDEO) {
            val m4a = File(appContext.cacheDir, "onda_audio_${stamp}.m4a")
            if (extractAudioTrackToM4a(appContext, uriString, m4a)) return m4a
            m4a.delete()
        }
        return copyToCache(appContext, uriString, stamp)
    }

    private fun copyToCache(context: Context, uriString: String, stamp: Long): File? {
        val uri = Uri.parse(uriString)
        val extension = extensionFor(context, uri)
        val out = File(context.cacheDir, "onda_audio_${stamp}.$extension")
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            if (out.length() > 0L) out else {
                out.delete()
                null
            }
        }.getOrNull()
    }

    private fun extensionFor(context: Context, uri: Uri): String {
        val name = MediaFiles.displayName(context, uri)
        val fromName = name?.substringAfterLast('.', "")?.lowercase()
        if (!fromName.isNullOrBlank() && fromName in KNOWN_EXTENSIONS) return fromName
        val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
        return when {
            "mpeg" in mime || "mp3" in mime -> "mp3"
            "mp4" in mime || "m4a" in mime || "aac" in mime -> "m4a"
            "wav" in mime || "wave" in mime -> "wav"
            "flac" in mime -> "flac"
            "ogg" in mime || "opus" in mime -> "ogg"
            "webm" in mime -> "webm"
            "matroska" in mime -> "mkv"
            "amr" in mime -> "amr"
            else -> "bin"
        }
    }

    private fun extractAudioTrackToM4a(context: Context, uriString: String, outFile: File): Boolean {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            extractor.setDataSource(context, Uri.parse(uriString), null)
            var audioTrack = -1
            var format: MediaFormat? = null
            for (index in 0 until extractor.trackCount) {
                val candidate = extractor.getTrackFormat(index)
                val mime = candidate.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrack = index
                    format = candidate
                    break
                }
            }
            if (audioTrack < 0 || format == null) return false
            extractor.selectTrack(audioTrack)

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outTrack = muxer.addTrack(format)
            muxer.start()

            val bufferSize = if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(64 * 1024)
            } else {
                1024 * 1024
            }
            val buffer = ByteBuffer.allocate(bufferSize)
            val info = MediaCodec.BufferInfo()
            var wrote = false
            while (true) {
                buffer.clear()
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                info.set(0, size, extractor.sampleTime.coerceAtLeast(0L), 0)
                muxer.writeSampleData(outTrack, buffer, info)
                wrote = true
                extractor.advance()
            }
            muxer.stop()
            wrote && outFile.length() > 0L
        } catch (_: Exception) {
            runCatching { muxer?.stop() }
            false
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
            if (!outFile.isFile || outFile.length() == 0L) outFile.delete()
        }
    }

    private val KNOWN_EXTENSIONS = setOf(
        "mp3", "m4a", "aac", "wav", "ogg", "opus", "flac", "amr",
        "mp4", "webm", "mkv", "3gp", "aiff", "w64",
    )
}
