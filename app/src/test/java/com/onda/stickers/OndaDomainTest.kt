package com.onda.stickers

import com.onda.stickers.domain.FrameMode
import com.onda.stickers.domain.MediaItem
import com.onda.stickers.domain.MediaKind
import com.onda.stickers.domain.PackKind
import com.onda.stickers.domain.SoundSource
import com.onda.stickers.domain.Sticker
import com.onda.stickers.domain.StickerPack
import com.onda.stickers.domain.WaRules
import com.onda.stickers.domain.canAddSticker
import com.onda.stickers.domain.canAddToWhatsApp
import com.onda.stickers.domain.formatSeconds
import com.onda.stickers.domain.markedInWhatsApp
import com.onda.stickers.domain.newDraft
import com.onda.stickers.domain.packAccepts
import com.onda.stickers.domain.renamed
import com.onda.stickers.domain.replacePack
import com.onda.stickers.domain.sanitizeTrim
import com.onda.stickers.domain.soundCount
import com.onda.stickers.domain.withSticker
import com.onda.stickers.domain.withoutSticker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OndaDomainTest {

    private fun sticker(id: String, hasSound: Boolean = false) = Sticker(
        id = id,
        hasSound = hasSound,
        soundSeconds = if (hasSound) 4.2f else null,
        frameMode = FrameMode.FIT,
    )

    private fun pack(
        id: String = "p",
        kind: PackKind = PackKind.ANIMATED,
        count: Int = 0,
        inWhatsApp: Boolean = false,
    ) = StickerPack(
        id = id,
        name = "Test",
        kind = kind,
        stickers = (1..count).map { sticker("s$it", hasSound = it <= 2) },
        inWhatsApp = inWhatsApp,
    )

    @Test
    fun `pack needs 3 to 30 stickers to be added to WhatsApp`() {
        assertFalse(pack(count = 0).canAddToWhatsApp())
        assertFalse(pack(count = 2).canAddToWhatsApp())
        assertTrue(pack(count = 3).canAddToWhatsApp())
        assertTrue(pack(count = 30).canAddToWhatsApp())
        assertEquals(3, WaRules.MIN_STICKERS)
        assertEquals(30, WaRules.MAX_STICKERS)
    }

    @Test
    fun `adding sticker respects the 30 sticker cap and resets WhatsApp status`() {
        val full = pack(count = 30, inWhatsApp = true)
        assertFalse(full.canAddSticker())
        val afterFull = full.withSticker(sticker("extra"))
        assertEquals(30, afterFull.stickers.size)
        assertTrue(afterFull.inWhatsApp)

        val almost = pack(count = 29, inWhatsApp = true)
        assertTrue(almost.canAddSticker())
        val after = almost.withSticker(sticker("extra"))
        assertEquals(30, after.stickers.size)
        assertFalse(after.inWhatsApp)
    }

    @Test
    fun `removing a sticker resets WhatsApp status and keeps order`() {
        val p = pack(count = 4, inWhatsApp = true)
        val after = p.withoutSticker("s2")
        assertEquals(listOf("s1", "s3", "s4"), after.stickers.map { it.id })
        assertFalse(after.inWhatsApp)
    }

    @Test
    fun `renaming ignores blank names and resets WhatsApp status`() {
        val p = pack(count = 4, inWhatsApp = true)
        assertEquals(p, p.renamed("   "))
        assertEquals(p, p.renamed("Test"))
        val renamed = p.renamed("  Nuevo nombre ")
        assertEquals("Nuevo nombre", renamed.name)
        assertFalse(renamed.inWhatsApp)
    }

    @Test
    fun `marking as added only works when the pack is eligible`() {
        val tooSmall = pack(count = 2)
        assertFalse(tooSmall.markedInWhatsApp().inWhatsApp)
        val eligible = pack(count = 3)
        assertTrue(eligible.markedInWhatsApp().inWhatsApp)
    }

    @Test
    fun `replacing a pack only touches the matching id`() {
        val a = pack(id = "a", count = 1)
        val b = pack(id = "b", count = 2)
        val updated = listOf(a, b).replacePack(b.renamed("New name"))
        assertEquals("Test", updated[0].name)
        assertEquals("New name", updated[1].name)
    }

    @Test
    fun `static packs only accept photos and animated packs accept video or gif`() {
        assertTrue(PackKind.STATIC.packAccepts(MediaKind.PHOTO))
        assertFalse(PackKind.STATIC.packAccepts(MediaKind.VIDEO))
        assertFalse(PackKind.STATIC.packAccepts(MediaKind.GIF))
        assertFalse(PackKind.ANIMATED.packAccepts(MediaKind.PHOTO))
        assertTrue(PackKind.ANIMATED.packAccepts(MediaKind.VIDEO))
        assertTrue(PackKind.ANIMATED.packAccepts(MediaKind.GIF))
    }

    @Test
    fun `sound defaults use the video track only for videos`() {
        assertEquals(SoundSource.VIDEO_TRACK, SoundSource.defaultFor(MediaKind.VIDEO))
        assertEquals(SoundSource.AUDIO_FILE, SoundSource.defaultFor(MediaKind.GIF))
        assertEquals(SoundSource.AUDIO_FILE, SoundSource.defaultFor(MediaKind.PHOTO))
    }

    @Test
    fun `new draft starts clean with the full 10 second window`() {
        val media = MediaItem(id = "m1", kind = MediaKind.VIDEO, label = "clip.mp4")
        val draft = newDraft(packId = "p", media = media)
        assertEquals("p", draft.packId)
        assertEquals(media, draft.media)
        assertEquals(FrameMode.FIT, draft.frameMode)
        assertEquals(0f, draft.clipStart)
        assertEquals(10f, draft.clipEnd)
        assertEquals(10f, draft.clipSeconds)
        assertEquals(SoundSource.VIDEO_TRACK, draft.soundSource)
        assertTrue(draft.soundEnabled)
        assertEquals(0f, draft.soundStart)
        assertEquals(10f, draft.soundEnd)
        assertNull(draft.textOverlay)
        assertFalse(draft.doodle)

        val gifDraft = newDraft(packId = "p", media = MediaItem("m2", MediaKind.GIF, "anim.gif"))
        assertEquals(SoundSource.AUDIO_FILE, gifDraft.soundSource)
    }

    @Test
    fun `trim stays inside 0 to 10 seconds with a minimum span`() {
        assertEquals(0f to 10f, sanitizeTrim(-2f, 12f))
        val (s1, e1) = sanitizeTrim(9.8f, 9.9f)
        assertEquals(9.5f, s1, 0.0001f)
        assertEquals(10f, e1, 0.0001f)
        val (s2, e2) = sanitizeTrim(5f, 3f)
        assertEquals(5f, s2, 0.0001f)
        assertEquals(5f + WaRules.MIN_TRIM_SPAN, e2, 0.0001f)
        val (s3, e3) = sanitizeTrim(0.8f, 6.9f)
        assertEquals(0.8f, s3, 0.0001f)
        assertEquals(6.9f, e3, 0.0001f)
    }

    @Test
    fun `seconds are formatted as m colon ss dot tenths`() {
        assertEquals("0:06.1", formatSeconds(6.1f))
        assertEquals("0:00.8", formatSeconds(0.8f))
        assertEquals("0:10.0", formatSeconds(10f))
        assertEquals("0:04.7", formatSeconds(4.7f))
    }

    @Test
    fun `published WhatsApp limits are kept as constants`() {
        assertEquals(100, WaRules.STATIC_MAX_KB)
        assertEquals(500, WaRules.ANIMATED_MAX_KB)
        assertEquals(256, WaRules.SOUND_MAX_KB)
        assertEquals(512, WaRules.STICKER_PX)
        assertEquals(10f, WaRules.MAX_CLIP_SECONDS)
        assertEquals(24, WaRules.MAX_TEXT_LENGTH)
    }
}
