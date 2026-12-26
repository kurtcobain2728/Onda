package com.onda.stickers

import com.onda.stickers.data.whatsapp.WhatsAppPolicy
import com.onda.stickers.whatsapp.StickerContentProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppPolicyTest {

    @Test
    fun `whatsapp versions are compared numerically`() {
        assertTrue(WhatsAppPolicy.isVersionAtLeast("2.26.48.10", "2.26.48.10"))
        assertTrue(WhatsAppPolicy.isVersionAtLeast("2.26.48.10.1", "2.26.48.10"))
        assertTrue(WhatsAppPolicy.isVersionAtLeast("2.26.49.0", "2.26.48.10"))
        assertTrue(WhatsAppPolicy.isVersionAtLeast("2.27", "2.26.48.10"))
        assertTrue(WhatsAppPolicy.isVersionAtLeast("3.0.0.0", "2.26.48.10"))
        assertFalse(WhatsAppPolicy.isVersionAtLeast("2.26.48.9", "2.26.48.10"))
        assertFalse(WhatsAppPolicy.isVersionAtLeast("2.26.47.99", "2.26.48.10"))
        assertFalse(WhatsAppPolicy.isVersionAtLeast("2.25.99.99", "2.26.48.10"))
        assertFalse(WhatsAppPolicy.isVersionAtLeast(null, "2.26.48.10"))
        assertFalse(WhatsAppPolicy.isVersionAtLeast("beta", "2.26.48.10"))
    }

    @Test
    fun `missing whatsapp is reported when neither app is installed`() {
        assertEquals(
            WhatsAppPolicy.Decision.MISSING_WHATSAPP,
            WhatsAppPolicy.decide(
                consumerInstalled = false,
                smbInstalled = false,
                consumerSupportsSound = false,
                smbSupportsSound = false,
                consumerWhitelisted = true,
                smbWhitelisted = true,
                needsSound = false,
            ),
        )
    }

    @Test
    fun `sound packs require whatsapp 2_26_48_10 or newer`() {
        assertEquals(
            WhatsAppPolicy.Decision.UPDATE_WHATSAPP_REQUIRED,
            WhatsAppPolicy.decide(
                consumerInstalled = true,
                smbInstalled = false,
                consumerSupportsSound = false,
                smbSupportsSound = false,
                consumerWhitelisted = false,
                smbWhitelisted = true,
                needsSound = true,
            ),
        )
        // Without sound the same old WhatsApp can still receive the pack.
        assertEquals(
            WhatsAppPolicy.Decision.LAUNCH_CONSUMER,
            WhatsAppPolicy.decide(
                consumerInstalled = true,
                smbInstalled = false,
                consumerSupportsSound = false,
                smbSupportsSound = false,
                consumerWhitelisted = false,
                smbWhitelisted = true,
                needsSound = false,
            ),
        )
        // Consumer is too old, Business is current -> send to Business.
        assertEquals(
            WhatsAppPolicy.Decision.LAUNCH_SMB,
            WhatsAppPolicy.decide(
                consumerInstalled = true,
                smbInstalled = true,
                consumerSupportsSound = false,
                smbSupportsSound = true,
                consumerWhitelisted = false,
                smbWhitelisted = false,
                needsSound = true,
            ),
        )
    }

    @Test
    fun `single installed whatsapp app is targeted directly`() {
        assertEquals(
            WhatsAppPolicy.Decision.LAUNCH_CONSUMER,
            WhatsAppPolicy.decide(
                consumerInstalled = true,
                smbInstalled = false,
                consumerSupportsSound = true,
                smbSupportsSound = false,
                consumerWhitelisted = false,
                smbWhitelisted = true,
                needsSound = true,
            ),
        )
        assertEquals(
            WhatsAppPolicy.Decision.LAUNCH_SMB,
            WhatsAppPolicy.decide(
                consumerInstalled = false,
                smbInstalled = true,
                consumerSupportsSound = false,
                smbSupportsSound = true,
                consumerWhitelisted = true,
                smbWhitelisted = false,
                needsSound = true,
            ),
        )
    }

    @Test
    fun `two installed apps use whitelist state to pick target or chooser`() {
        fun decide(consumerWhite: Boolean, smbWhite: Boolean) = WhatsAppPolicy.decide(
            consumerInstalled = true,
            smbInstalled = true,
            consumerSupportsSound = true,
            smbSupportsSound = true,
            consumerWhitelisted = consumerWhite,
            smbWhitelisted = smbWhite,
            needsSound = false,
        )
        assertEquals(WhatsAppPolicy.Decision.LAUNCH_CHOOSER, decide(false, false))
        assertEquals(WhatsAppPolicy.Decision.LAUNCH_CONSUMER, decide(false, true))
        assertEquals(WhatsAppPolicy.Decision.LAUNCH_SMB, decide(true, false))
        assertEquals(WhatsAppPolicy.Decision.ALREADY_ADDED, decide(true, true))
    }

    @Test
    fun `already whitelisted single app is reported as already added`() {
        assertEquals(
            WhatsAppPolicy.Decision.ALREADY_ADDED,
            WhatsAppPolicy.decide(
                consumerInstalled = true,
                smbInstalled = false,
                consumerSupportsSound = true,
                smbSupportsSound = false,
                consumerWhitelisted = true,
                smbWhitelisted = true,
                needsSound = true,
            ),
        )
    }

    @Test
    fun `provider column names match the whatsapp contract`() {
        assertEquals("sticker_sound_file_name", StickerContentProvider.STICKER_SOUND_FILE_NAME_IN_QUERY)
        assertEquals("sticker_file_name", StickerContentProvider.STICKER_FILE_NAME_IN_QUERY)
        assertEquals("sticker_emoji", StickerContentProvider.STICKER_FILE_EMOJI_IN_QUERY)
        assertEquals("sticker_accessibility_text", StickerContentProvider.STICKER_FILE_ACCESSIBILITY_TEXT_IN_QUERY)
        assertEquals("image_data_version", StickerContentProvider.IMAGE_DATA_VERSION)
        assertEquals("animated_sticker_pack", StickerContentProvider.ANIMATED_STICKER_PACK)
        assertEquals("whatsapp_will_not_cache_stickers", StickerContentProvider.AVOID_CACHE)
        assertEquals(".stickercontentprovider", StickerContentProvider.AUTHORITY_SUFFIX)
        assertEquals("com.whatsapp.intent.action.ENABLE_STICKER_PACK", com.onda.stickers.data.whatsapp.WhatsAppBridge.ACTION_ENABLE_STICKER_PACK)
    }
}
