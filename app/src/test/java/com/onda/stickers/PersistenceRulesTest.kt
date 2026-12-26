package com.onda.stickers

import com.onda.stickers.domain.MediaItem
import com.onda.stickers.domain.MediaKind
import com.onda.stickers.domain.PackKind
import com.onda.stickers.domain.Sticker
import com.onda.stickers.domain.StickerDefaults
import com.onda.stickers.domain.StickerPack
import com.onda.stickers.domain.artworkPath
import com.onda.stickers.domain.markedInWhatsApp
import com.onda.stickers.domain.newDraft
import com.onda.stickers.domain.renamed
import com.onda.stickers.domain.withSticker
import com.onda.stickers.domain.withoutSticker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersistenceRulesTest {

    private fun sticker(id: String, artPath: String? = null) = Sticker(
        id = id,
        artPath = artPath,
        emojis = listOf("📷"),
        accessibilityText = "Test sticker",
    )

    @Test
    fun `pack version bumps on sticker or name changes and resets whatsapp`() {
        val base = StickerPack(id = "pack-1000", name = "Test", kind = PackKind.STATIC)
        assertEquals(1L, base.imageDataVersion)

        val added = base.withSticker(sticker("st-1000"))
        assertEquals(2L, added.imageDataVersion)
        assertEquals(1, added.stickers.size)
        assertFalse(added.inWhatsApp)

        val renamed = added.renamed("Nuevo")
        assertEquals(3L, renamed.imageDataVersion)
        assertEquals("Nuevo", renamed.name)
        assertFalse(renamed.inWhatsApp)

        val eligible = renamed.copy(
            stickers = renamed.stickers + sticker("st-1001") + sticker("st-1002"),
        )
        val marked = eligible.markedInWhatsApp()
        assertTrue(marked.inWhatsApp)
        assertEquals(3L, marked.imageDataVersion)

        val removed = marked.withoutSticker("st-1000")
        assertEquals(4L, removed.imageDataVersion)
        assertFalse(removed.inWhatsApp)
        assertEquals(2, removed.stickers.size)

        assertEquals(removed, removed.renamed("   "))
        assertEquals(removed, removed.renamed("Nuevo"))
        assertEquals(removed, removed.withoutSticker("does-not-exist"))
    }

    @Test
    fun `a full pack ignores extra stickers without bumping its version`() {
        val full = StickerPack(
            id = "pack-1",
            name = "Full",
            kind = PackKind.STATIC,
            stickers = (1..30).map { sticker("st-$it") },
            inWhatsApp = true,
            imageDataVersion = 7L,
        )
        val same = full.withSticker(sticker("st-extra"))
        assertEquals(full, same)
        assertEquals(7L, same.imageDataVersion)
        assertTrue(same.inWhatsApp)
    }

    @Test
    fun `pack artwork prefers the tray icon and falls back to the first sticker`() {
        val first = sticker("st-1", artPath = "/data/app/stickers/pack-1/st-1.webp")
        val pack = StickerPack(
            id = "pack-1",
            name = "Art",
            kind = PackKind.STATIC,
            stickers = listOf(first, sticker("st-2", artPath = null)),
            trayIconPath = "/data/app/stickers/pack-1/tray_icon.png",
        )
        assertEquals("/data/app/stickers/pack-1/tray_icon.png", pack.artworkPath())
        assertEquals(first.artPath, pack.copy(trayIconPath = null).artworkPath())
        assertEquals(null, pack.copy(trayIconPath = null, stickers = emptyList()).artworkPath())
    }

    @Test
    fun `every new sticker gets a whatsapp emoji and bounded accessibility text`() {
        assertEquals(listOf("📷"), StickerDefaults.emojisFor(MediaKind.PHOTO))
        assertEquals(listOf("🎬"), StickerDefaults.emojisFor(MediaKind.VIDEO))
        assertEquals(listOf("✨"), StickerDefaults.emojisFor(MediaKind.GIF))

        val photo = newDraft("p", MediaItem("m", MediaKind.PHOTO, "IMG_1234.jpg"))
        assertEquals("IMG_1234.jpg", StickerDefaults.accessibilityText(PackKind.STATIC, photo))
        assertEquals("Hola", StickerDefaults.accessibilityText(PackKind.STATIC, photo.copy(textOverlay = "  Hola  ")))

        val longText = photo.copy(textOverlay = "x".repeat(300))
        assertEquals(125, StickerDefaults.accessibilityText(PackKind.STATIC, longText).length)
        assertEquals(255, StickerDefaults.accessibilityText(PackKind.ANIMATED, longText).length)

        val blankLabel = newDraft("p", MediaItem("m", MediaKind.VIDEO, "   "))
        assertEquals("Onda sticker", StickerDefaults.accessibilityText(PackKind.ANIMATED, blankLabel))
    }
}
