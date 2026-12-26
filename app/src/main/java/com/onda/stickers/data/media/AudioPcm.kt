package com.onda.stickers.data.media

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

data class PcmFileInfo(
    val file: File,
    val sampleRate: Int,
    val channels: Int,
)

/**
 * Decodes the audio track of any content URI with MediaCodec and writes raw
 * little-endian PCM16 into [outFile] (first [maxSeconds] seconds). The decoder
 * output may be PCM16 or float; both are normalized to PCM16.
 */
object AudioPcm {
    private const val TIMEOUT_US = 10_000L

    suspend fun decodeFirstSeconds(
        context: Context,
        uri: String,
        outFile: File,
        maxSeconds: Float = 10f,
    ): PcmFileInfo? = withContext(Dispatchers.IO) {
        runCatching { decodeBlocking(context, uri, outFile, maxSeconds) }.getOrNull()
    }

    private fun decodeBlocking(
        context: Context,
        uri: String,
        outFile: File,
        maxSeconds: Float,
    ): PcmFileInfo? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var output: BufferedOutputStream? = null
        try {
            extractor.setDataSource(context, Uri.parse(uri), null)
            var audioTrack = -1
            var inputFormat: MediaFormat? = null
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                if (format.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    audioTrack = index
                    inputFormat = format
                    break
                }
            }
            if (audioTrack < 0 || inputFormat == null) return null
            extractor.selectTrack(audioTrack)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return null

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            var sampleRate = inputFormat.intOr(MediaFormat.KEY_SAMPLE_RATE, 44_100)
            var channels = inputFormat.intOr(MediaFormat.KEY_CHANNEL_COUNT, 1).coerceAtLeast(1)
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
            var maxFrames = (sampleRate * maxSeconds).toInt().coerceAtLeast(1)
            var framesWritten = 0
            var totalFrames = 0L

            val sink = BufferedOutputStream(FileOutputStream(outFile), 1 shl 16)
            output = sink
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                if (!inputDone) {
                    val inputIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inputIndex >= 0) {
                        val inputBuffer = codec.getInputBuffer(inputIndex)
                        val sampleSize =
                            if (inputBuffer != null) extractor.readSampleData(inputBuffer, 0) else -1
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(
                                inputIndex,
                                0,
                                0,
                                0L,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                            )
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(
                                inputIndex,
                                0,
                                sampleSize,
                                extractor.sampleTime.coerceAtLeast(0L),
                                0,
                            )
                            extractor.advance()
                        }
                    }
                }

                val outputIndex = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                when {
                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val format = codec.outputFormat
                        sampleRate = format.intOr(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
                        channels = format.intOr(MediaFormat.KEY_CHANNEL_COUNT, channels).coerceAtLeast(1)
                        pcmEncoding =
                            if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                format.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            } else {
                                AudioFormat.ENCODING_PCM_16BIT
                            }
                        maxFrames = (sampleRate * maxSeconds).toInt().coerceAtLeast(1)
                        framesWritten = 0
                    }

                    outputIndex >= 0 -> {
                        val buffer = codec.getOutputBuffer(outputIndex)
                        if (buffer != null && bufferInfo.size > 0) {
                            buffer.position(bufferInfo.offset)
                            buffer.limit(bufferInfo.offset + bufferInfo.size)
                            val written = writePcm(
                                buffer = buffer,
                                pcmEncoding = pcmEncoding,
                                channels = channels,
                                maxFrames = maxFrames - framesWritten,
                                sink = sink,
                            )
                            framesWritten += written
                            totalFrames += written
                        }
                        codec.releaseOutputBuffer(outputIndex, false)
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0 ||
                            framesWritten >= maxFrames
                        ) {
                            outputDone = true
                        }
                    }
                }
            }
            sink.flush()
            if (totalFrames <= 0L) return null
            return PcmFileInfo(outFile, sampleRate, channels)
        } finally {
            runCatching { output?.close() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /** Writes whole interleaved frames as PCM16 LE; returns the number of frames written. */
    private fun writePcm(
        buffer: ByteBuffer,
        pcmEncoding: Int,
        channels: Int,
        maxFrames: Int,
        sink: BufferedOutputStream,
    ): Int {
        if (maxFrames <= 0) return 0
        val littleEndian = buffer.order(ByteOrder.LITTLE_ENDIAN)
        if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
            val floats = littleEndian.asFloatBuffer()
            val frames = minOf(floats.remaining() / channels, maxFrames)
            if (frames <= 0) return 0
            val bytes = ByteArray(frames * channels * 2)
            val out = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            repeat(frames * channels) {
                val value = floats.get().coerceIn(-1f, 1f)
                out.putShort((value * 32767f).roundToInt().toShort())
            }
            sink.write(bytes)
            return frames
        }
        val shorts = littleEndian.asShortBuffer()
        val frames = minOf(shorts.remaining() / channels, maxFrames)
        if (frames <= 0) return 0
        val bytes = ByteArray(frames * channels * 2)
        val out = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        repeat(frames * channels) { out.putShort(shorts.get()) }
        sink.write(bytes)
        return frames
    }

    private fun MediaFormat.intOr(key: String, fallback: Int): Int =
        if (containsKey(key)) getInteger(key) else fallback
}
