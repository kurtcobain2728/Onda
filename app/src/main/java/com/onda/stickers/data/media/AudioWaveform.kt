package com.onda.stickers.data.media

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.sqrt

/**
 * Accumulates decoded PCM frames into [bucketCount] energy buckets over the
 * first [maxSeconds] of audio. Pure JVM code, covered by unit tests.
 */
class PcmBucketAccumulator(
    sampleRate: Int,
    channels: Int,
    maxSeconds: Float,
    bucketCount: Int,
) {
    private val channelCount = channels.coerceAtLeast(1)
    private val buckets = bucketCount.coerceAtLeast(1)
    private val energy = DoubleArray(buckets)
    private val frames = LongArray(buckets)
    val maxFrames: Int = (sampleRate.coerceAtLeast(1) * maxSeconds).toInt().coerceAtLeast(1)

    var framesAdded: Int = 0
        private set

    val isFull: Boolean get() = framesAdded >= maxFrames

    fun addShorts(buffer: ShortBuffer) {
        while (!isFull && buffer.remaining() >= channelCount) {
            var sum = 0.0
            repeat(channelCount) {
                val value = buffer.get() / 32768.0
                sum += value * value
            }
            accumulate(sum / channelCount)
        }
    }

    fun addFloats(buffer: FloatBuffer) {
        while (!isFull && buffer.remaining() >= channelCount) {
            var sum = 0.0
            repeat(channelCount) {
                val value = buffer.get().toDouble()
                sum += value * value
            }
            accumulate(sum / channelCount)
        }
    }

    /** Convenience entry point for tests: [sampleCount] is the number of shorts to read. */
    fun add(samples: ShortArray, offset: Int = 0, sampleCount: Int = samples.size - offset) {
        addShorts(ShortBuffer.wrap(samples, offset, sampleCount))
    }

    fun add(samples: FloatArray) {
        addFloats(FloatBuffer.wrap(samples))
    }

    private fun accumulate(frameEnergy: Double) {
        if (framesAdded >= maxFrames) return
        val bucket = ((framesAdded.toLong() * buckets) / maxFrames).toInt().coerceIn(0, buckets - 1)
        energy[bucket] += frameEnergy
        frames[bucket]++
        framesAdded++
    }

    /**
     * Normalised 0..1 amplitudes ready for the waveform view. RMS energy is
     * scaled against the loudest bucket and square-rooted so quiet speech stays
     * visible. Returns an empty list for digital silence or no samples.
     */
    fun amplitudes(): List<Float> {
        if (framesAdded == 0) return emptyList()
        val rms = DoubleArray(buckets) { bucket ->
            if (frames[bucket] == 0L) 0.0 else sqrt(energy[bucket] / frames[bucket])
        }
        val loudest = rms.maxOrNull() ?: 0.0
        if (loudest <= 1e-9) return emptyList()
        return rms.map { value ->
            sqrt((value / loudest).coerceIn(0.0, 1.0)).toFloat().coerceIn(0f, 1f)
        }
    }
}

/** Decodes the audio track of any content URI with MediaCodec and returns waveform amplitudes. */
object AudioWaveform {
    private const val TIMEOUT_US = 10_000L

    suspend fun extract(
        context: Context,
        uri: String,
        maxSeconds: Float = 10f,
        bucketCount: Int = 64,
    ): List<Float> = withContext(Dispatchers.IO) {
        runCatching { extractBlocking(context, uri, maxSeconds, bucketCount) }
            .getOrDefault(emptyList())
    }

    private fun extractBlocking(
        context: Context,
        uri: String,
        maxSeconds: Float,
        bucketCount: Int,
    ): List<Float> {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, Uri.parse(uri), null)
            var audioTrack = -1
            var inputFormat: MediaFormat? = null
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrack = index
                    inputFormat = format
                    break
                }
            }
            if (audioTrack < 0 || inputFormat == null) return emptyList()

            extractor.selectTrack(audioTrack)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return emptyList()
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            var accumulator = newAccumulator(inputFormat, maxSeconds, bucketCount)
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
            var inputDone = false
            var outputDone = false
            val bufferInfo = MediaCodec.BufferInfo()

            while (!outputDone && !accumulator.isFull) {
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
                        val outputFormat = codec.outputFormat
                        accumulator = newAccumulator(outputFormat, maxSeconds, bucketCount)
                        pcmEncoding =
                            if (outputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                outputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            } else {
                                AudioFormat.ENCODING_PCM_16BIT
                            }
                    }

                    outputIndex >= 0 -> {
                        val outputBuffer = codec.getOutputBuffer(outputIndex)
                        if (outputBuffer != null && bufferInfo.size > 0) {
                            outputBuffer.position(bufferInfo.offset)
                            outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                            if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                accumulator.addFloats(
                                    outputBuffer.order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer(),
                                )
                            } else {
                                accumulator.addShorts(
                                    outputBuffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer(),
                                )
                            }
                        }
                        codec.releaseOutputBuffer(outputIndex, false)
                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            outputDone = true
                        }
                    }
                }
            }
            return accumulator.amplitudes()
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun newAccumulator(
        format: MediaFormat,
        maxSeconds: Float,
        bucketCount: Int,
    ): PcmBucketAccumulator {
        val sampleRate =
            if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                44_100
            }
        val channels =
            if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else {
                1
            }
        return PcmBucketAccumulator(sampleRate, channels, maxSeconds, bucketCount)
    }
}
