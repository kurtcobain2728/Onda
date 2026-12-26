package com.onda.stickers

import android.Manifest
import com.onda.stickers.data.media.GalleryPermissions
import com.onda.stickers.data.media.MediaMime
import com.onda.stickers.data.media.MediaSizing
import com.onda.stickers.domain.MediaKind
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaGalleryTest {

    @Test
    fun `mime types map to photo gif and video kinds`() {
        assertEquals(MediaKind.PHOTO, MediaMime.kindFor("image/jpeg"))
        assertEquals(MediaKind.PHOTO, MediaMime.kindFor("image/png"))
        assertEquals(MediaKind.GIF, MediaMime.kindFor("image/gif"))
        assertEquals(MediaKind.GIF, MediaMime.kindFor("IMAGE/GIF"))
        assertEquals(MediaKind.VIDEO, MediaMime.kindFor("video/mp4", isVideo = true))
        assertEquals(MediaKind.VIDEO, MediaMime.kindFor(null, isVideo = true))
        assertTrue(MediaMime.isGif("image/gif"))
        assertFalse(MediaMime.isGif("image/webp"))
        assertFalse(MediaMime.isGif(null))
    }

    @Test
    fun `duration labels round to seconds and stay readable`() {
        assertEquals("0:07", MediaMime.formatDuration(7_400))
        assertEquals("0:08", MediaMime.formatDuration(7_600))
        assertEquals("1:05", MediaMime.formatDuration(65_000))
        assertEquals("10:00", MediaMime.formatDuration(600_000))
        assertNull(MediaMime.formatDuration(null))
        assertNull(MediaMime.formatDuration(0))
        assertNull(MediaMime.formatDuration(-10))
    }

    @Test
    fun `gallery permissions follow the android storage model`() {
        assertArrayEquals(
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE),
            GalleryPermissions.permissionsFor(MediaKind.PHOTO, sdkInt = 26),
        )
        assertArrayEquals(
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE),
            GalleryPermissions.permissionsFor(MediaKind.VIDEO, sdkInt = 32),
        )
        assertArrayEquals(
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES),
            GalleryPermissions.permissionsFor(MediaKind.PHOTO, sdkInt = 33),
        )
        assertArrayEquals(
            arrayOf(Manifest.permission.READ_MEDIA_IMAGES),
            GalleryPermissions.permissionsFor(MediaKind.GIF, sdkInt = 34),
        )
        assertArrayEquals(
            arrayOf(Manifest.permission.READ_MEDIA_VIDEO),
            GalleryPermissions.permissionsFor(MediaKind.VIDEO, sdkInt = 35),
        )
    }

    @Test
    fun `full permission grants access on every version`() {
        assertTrue(
            GalleryPermissions.hasAccess(MediaKind.PHOTO, sdkInt = 26) {
                it == Manifest.permission.READ_EXTERNAL_STORAGE
            },
        )
        assertTrue(
            GalleryPermissions.hasAccess(MediaKind.GIF, sdkInt = 33) {
                it == Manifest.permission.READ_MEDIA_IMAGES
            },
        )
        assertTrue(
            GalleryPermissions.hasAccess(MediaKind.VIDEO, sdkInt = 34) {
                it == Manifest.permission.READ_MEDIA_VIDEO
            },
        )
        assertFalse(
            GalleryPermissions.hasAccess(MediaKind.VIDEO, sdkInt = 33) {
                it == Manifest.permission.READ_MEDIA_IMAGES
            },
        )
    }

    @Test
    fun `partial visual user selection counts as access only on android 14 plus`() {
        val selectedOnly = setOf(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        assertTrue(GalleryPermissions.hasAccess(MediaKind.PHOTO, sdkInt = 34) { it in selectedOnly })
        assertTrue(GalleryPermissions.hasAccess(MediaKind.VIDEO, sdkInt = 34) { it in selectedOnly })
        assertFalse(GalleryPermissions.hasAccess(MediaKind.PHOTO, sdkInt = 33) { it in selectedOnly })
        assertFalse(GalleryPermissions.hasAccess(MediaKind.PHOTO, sdkInt = 34) { false })
    }

    @Test
    fun `bitmap sampling halves until the requested size fits`() {
        assertEquals(1, MediaSizing.sampleSizeFor(512, 512, 512))
        assertEquals(1, MediaSizing.sampleSizeFor(1000, 800, 512))
        assertEquals(2, MediaSizing.sampleSizeFor(1800, 1600, 512))
        assertEquals(4, MediaSizing.sampleSizeFor(4000, 3000, 512))
        assertEquals(8, MediaSizing.sampleSizeFor(8000, 6000, 512))
        assertEquals(1, MediaSizing.sampleSizeFor(0, 0, 512))
        assertEquals(1, MediaSizing.sampleSizeFor(1000, 1000, 0))
    }

    @Test
    fun `generic labels exist for media without a display name`() {
        assertEquals("Photo", MediaMime.defaultLabel(MediaKind.PHOTO))
        assertEquals("Video", MediaMime.defaultLabel(MediaKind.VIDEO))
        assertEquals("GIF", MediaMime.defaultLabel(MediaKind.GIF))
    }
}
