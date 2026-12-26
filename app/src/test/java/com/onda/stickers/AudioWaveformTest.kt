package com.onda.stickers

import com.onda.stickers.data.media.PcmBucketAccumulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioWaveformTest {

    private fun constant(value: Float, frames: Int, channels: Int = 1): FloatArray =
        FloatArray(frames * channels) { value }

    @Test
    fun `pcm energy is averaged per bucket and normalised`() {
        val accumulator = PcmBucketAccumulator(
            sampleRate = 1_000,
            channels = 1,
            maxSeconds = 1f,
            bucketCount = 4,
        )
        // 1000 frames -> 250 frames per bucket.
        accumulator.add(constant(0.1f, 250))
        accumulator.add(constant(0.5f, 250))
        accumulator.add(constant(0.25f, 250))
        accumulator.add(constant(0.0f, 250))

        val amplitudes = accumulator.amplitudes()
        assertEquals(4, amplitudes.size)
        assertEquals(1000, accumulator.framesAdded)
        // Bucket 1 is the loudest -> 1.0 after sqrt scaling.
        assertEquals(1f, amplitudes[1], 0.001f)
        assertTrue(amplitudes[2] > amplitudes[0])
        assertTrue(amplitudes[0] > 0f)
        assertEquals(0f, amplitudes[3], 0.0001f)
        assertTrue(amplitudes.all { it in 0f..1f })
    }

    @Test
    fun `stereo frames are averaged across channels instead of summed`() {
        val mono = PcmBucketAccumulator(1_000, channels = 1, maxSeconds = 1f, bucketCount = 1)
        mono.add(constant(0.5f, 100))
        val stereo = PcmBucketAccumulator(1_000, channels = 2, maxSeconds = 1f, bucketCount = 1)
        stereo.add(constant(0.5f, 100, channels = 2))

        assertEquals(mono.framesAdded, stereo.framesAdded)
        assertEquals(mono.amplitudes()[0], stereo.amplitudes()[0], 0.0001f)
    }

    @Test
    fun `short samples and silence are handled safely`() {
        val accumulator = PcmBucketAccumulator(1_000, channels = 2, maxSeconds = 1f, bucketCount = 4)
        // Odd trailing sample must be ignored for stereo.
        accumulator.add(shortArrayOf(16_384, -16_384, 3_000))
        assertEquals(1, accumulator.framesAdded)
        assertTrue(accumulator.amplitudes().isNotEmpty())

        val silent = PcmBucketAccumulator(1_000, channels = 1, maxSeconds = 1f, bucketCount = 4)
        silent.add(constant(0f, 100))
        assertEquals(emptyList<Float>(), silent.amplitudes())

        val empty = PcmBucketAccumulator(1_000, channels = 1, maxSeconds = 1f, bucketCount = 4)
        assertEquals(emptyList<Float>(), empty.amplitudes())
    }

    @Test
    fun `accumulator stops at the max seconds window`() {
        val accumulator = PcmBucketAccumulator(
            sampleRate = 1_000,
            channels = 1,
            maxSeconds = 0.5f,
            bucketCount = 2,
        )
        assertEquals(500, accumulator.maxFrames)
        accumulator.add(constant(0.4f, 1_200))
        assertEquals(500, accumulator.framesAdded)
        assertTrue(accumulator.isFull)
        assertEquals(2, accumulator.amplitudes().size)
    }

    @Test
    fun `short pcm buffer uses signed 16 bit scaling`() {
        val accumulator = PcmBucketAccumulator(1_000, channels = 1, maxSeconds = 1f, bucketCount = 1)
        val samples = ShortArray(100) { Short.MAX_VALUE }
        accumulator.add(samples)
        assertEquals(100, accumulator.framesAdded)
        assertEquals(1f, accumulator.amplitudes()[0], 0.001f)

        val odd = PcmBucketAccumulator(1_000, channels = 1, maxSeconds = 1f, bucketCount = 1)
        odd.add(shortArrayOf(0, 0, 0), offset = 1, sampleCount = 1)
        assertEquals(1, odd.framesAdded)
        assertFalse(odd.amplitudes().isNotEmpty())
    }
}
