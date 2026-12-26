package com.onda.stickers

import com.onda.stickers.data.export.ExportPlanner
import com.onda.stickers.domain.PackKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportPlannerTest {

    @Test
    fun `limits follow WhatsApp sticker rules`() {
        assertEquals(100L * 1024L, ExportPlanner.limitBytes(PackKind.STATIC))
        assertEquals(500L * 1024L, ExportPlanner.limitBytes(PackKind.ANIMATED))
        assertEquals(256L * 1024L, ExportPlanner.SOUND_LIMIT_BYTES)
        assertEquals(512, ExportPlanner.STICKER_SIZE)
    }

    @Test
    fun `quality ladders get progressively cheaper`() {
        assertTrue(ExportPlanner.staticQualityLadder.size >= 5)
        assertTrue(ExportPlanner.staticQualityLadder.zipWithNext().all { (a, b) -> a > b })
        assertTrue(ExportPlanner.staticQualityLadder.all { it in 0..100 })

        val animated = ExportPlanner.animatedQualityLadder
        assertTrue(animated.size >= 5)
        assertTrue(animated.all { it.fps in 1..15 && it.quality in 0..100 })
        assertTrue(animated.zipWithNext().all { (a, b) -> a.quality > b.quality })
        assertTrue(animated.last().fps <= 8)
        assertTrue(ExportPlanner.audioBitrateLadderKbps.zipWithNext().all { (a, b) -> a > b })
    }

    @Test
    fun `frame count honours the ten second sticker cap and minimum span`() {
        assertEquals(150, ExportPlanner.frameCount(10f, 15))
        assertEquals(120, ExportPlanner.frameCount(10f, 12))
        assertEquals(8, ExportPlanner.frameCount(0.5f, 15))
        assertEquals(8, ExportPlanner.frameCount(0.01f, 15))
        assertEquals(150, ExportPlanner.frameCount(20f, 15))
        assertEquals(60, ExportPlanner.frameCount(10f, 6))
        assertEquals(30, ExportPlanner.frameCount(5f, 6))
    }

    @Test
    fun `static webp args request a 512 square libwebp still`() {
        val args = ExportPlanner.staticWebpArgs("/tmp/st.webp", quality = 65)
        assertTrue(args.containsAll(listOf("rawvideo", "rgba", "512x512", "libwebp", "picture", "webp")))
        assertEquals("65", args[args.indexOf("-quality") + 1])
        assertEquals("1", args[args.indexOf("-frames:v") + 1])
        assertEquals("/tmp/st.webp", args.last())
    }

    @Test
    fun `animated webp args request libwebp_anim with infinite loop`() {
        val args = ExportPlanner.animatedWebpArgs("/tmp/anim.webp", fps = 12, quality = 40)
        assertTrue(args.containsAll(listOf("rawvideo", "rgba", "512x512", "libwebp_anim", "picture")))
        assertEquals("12", args[args.indexOf("-framerate") + 1])
        assertEquals("40", args[args.indexOf("-quality") + 1])
        assertEquals("0", args[args.indexOf("-loop") + 1])
        assertEquals("rawvideo", args[args.indexOf("-f") + 1])
        assertEquals("/tmp/anim.webp", args.last())
    }

    @Test
    fun `opus args use the official loudnorm recipe with clipping`() {
        val args = ExportPlanner.opusArgs(
            pcmPath = "/tmp/pcm.raw",
            sampleRate = 48_000,
            channels = 2,
            startSeconds = 1.25f,
            durationSeconds = 3.5f,
            bitrateKbps = 32,
            outputPath = "/tmp/sound.opus",
        )
        assertTrue(args.containsAll(listOf("s16le", "loudnorm,aresample=48000:async=1:first_pts=0", "libopus", "32k", "ogg")))
        assertEquals("48000", args[args.indexOf("-ar") + 1])
        assertEquals("2", args[args.indexOf("-ac") + 1])
        assertEquals("1.250", args[args.indexOf("-ss") + 1])
        assertEquals("3.500", args[args.indexOf("-t") + 1])
        assertEquals("-1", args[args.indexOf("-map_metadata") + 1])
        assertEquals("/tmp/sound.opus", args.last())

        val clamped = ExportPlanner.opusArgs("/p", 48_000, 1, 11f, 99f, 32, "/o")
        val ss = clamped[clamped.indexOf("-ss") + 1].toFloat()
        val t = clamped[clamped.indexOf("-t") + 1].toFloat()
        assertTrue(ss <= 9.9f)
        assertTrue(ss + t <= 10.0f + 0.001f)
    }

    @Test
    fun `webp validation checks RIFF header and animation chunks`() {
        fun chunk(id: String, size: Int = 0): ByteArray {
            val bytes = ByteArray(8 + size + (size and 1))
            id.toByteArray(Charsets.US_ASCII).copyInto(bytes, 0)
            bytes[4] = (size and 0xFF).toByte()
            bytes[5] = ((size shr 8) and 0xFF).toByte()
            bytes[6] = ((size shr 16) and 0xFF).toByte()
            bytes[7] = ((size shr 24) and 0xFF).toByte()
            return bytes
        }
        fun riff(vararg chunks: ByteArray): ByteArray {
            val body = chunks.fold(ByteArray(0)) { acc, c -> acc + c }
            val header = ByteArray(12)
            "RIFF".toByteArray(Charsets.US_ASCII).copyInto(header, 0)
            "WEBP".toByteArray(Charsets.US_ASCII).copyInto(header, 8)
            return header + body
        }

        val still = riff(chunk("VP8 ", 4))
        val animated = riff(chunk("VP8X", 10), chunk("ANIM", 6), chunk("ANMF", 2))
        assertTrue(ExportPlanner.isValidWebp(still, animated = false))
        assertTrue(ExportPlanner.isValidWebp(still, animated = true).not())
        assertTrue(ExportPlanner.isValidWebp(animated, animated = true))
        assertFalse(ExportPlanner.isValidWebp(ByteArray(4), animated = false))
        assertFalse(ExportPlanner.isValidWebp("RIFFxxxxAVI ".toByteArray(), animated = false))
    }

    @Test
    fun `opus validation and duration read ogg pages`() {
        fun oggPage(granule: Long, payload: ByteArray): ByteArray {
            val segments = if (payload.isEmpty()) 0 else 1
            val page = ByteArray(27 + segments + payload.size)
            "OggS".toByteArray(Charsets.US_ASCII).copyInto(page, 0)
            page[4] = 0
            page[5] = 0
            for (i in 0 until 8) {
                page[6 + i] = ((granule ushr (8 * i)) and 0xFF).toByte()
            }
            page[26] = segments.toByte()
            if (segments == 1) {
                page[27] = payload.size.toByte()
                payload.copyInto(page, 28)
            }
            return page
        }
        val header = oggPage(0, "OpusHead".toByteArray(Charsets.US_ASCII) + ByteArray(11))
        val end = oggPage(96_000, ByteArray(10))
        val opus = header + end
        assertTrue(ExportPlanner.isValidOpusOgg(opus))
        assertEquals(2.0f, ExportPlanner.opusDurationSeconds(opus) ?: 0f, 0.001f)
        assertNotNull(ExportPlanner.opusDurationSeconds(opus))
        assertNull(ExportPlanner.opusDurationSeconds(ByteArray(8)))
        assertFalse(ExportPlanner.isValidOpusOgg("OggSxxxx".toByteArray()))
    }

    @Test
    fun `output file names stay inside the WhatsApp limits`() {
        assertTrue(ExportPlanner.isSafeFileName("st-1000_sound.opus"))
        assertTrue(ExportPlanner.isSafeFileName("st-1000.webp"))
        assertFalse(ExportPlanner.isSafeFileName("a/b.webp"))
        assertFalse(ExportPlanner.isSafeFileName("a\\b.webp"))
        assertFalse(ExportPlanner.isSafeFileName(".."))
        assertFalse(ExportPlanner.isSafeFileName("a".repeat(129)))
        assertFalse(ExportPlanner.isSafeFileName(""))
        assertFalse(ExportPlanner.isSafeFileName("con espacio.opus"))
    }
}
