package com.onda.stickers.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.onda.stickers.data.media.MediaFrames
import com.onda.stickers.data.media.MediaImages
import com.onda.stickers.domain.MediaKind
import com.onda.stickers.ui.theme.OndaLabel
import kotlinx.coroutines.delay

/** Renders a real MediaStore thumbnail from a content URI, with an icon fallback. */
@Composable
fun MediaThumbnail(
    uri: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    sizePx: Int = MediaImages.DEFAULT_THUMB_PX,
    placeholderIcon: ImageVector = Icons.Rounded.Image,
    placeholderTint: Color = OndaLabel,
) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = uri,
        key2 = sizePx,
    ) {
        value = uri?.let { MediaImages.thumbnail(context.applicationContext, it, sizePx) }
    }
    val image = bitmap
    if (image != null) {
        Image(
            bitmap = image.asImageBitmap(),
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier,
        )
    } else {
        Box(modifier, contentAlignment = Alignment.Center) {
            Icon(
                imageVector = placeholderIcon,
                contentDescription = null,
                tint = placeholderTint,
                modifier = Modifier.fillMaxSize(0.38f),
            )
        }
    }
}

/**
 * Editor preview: draws the real photo, or the real frame of a video/GIF at
 * [timeMs]. Frame extraction is debounced so dragging the filmstrip stays fluid.
 */
@Composable
fun EditorFrame(
    uri: String?,
    kind: MediaKind,
    timeMs: Long,
    modifier: Modifier = Modifier,
    sizePx: Int = MediaImages.DEFAULT_FRAME_PX,
    contentScale: ContentScale = ContentScale.Fit,
    placeholderTint: Color = OndaLabel,
) {
    val context = LocalContext.current
    val effectiveTime = if (kind == MediaKind.PHOTO) 0L else (timeMs.coerceAtLeast(0L) / 100L) * 100L
    val bitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = uri,
        key2 = kind,
        key3 = effectiveTime,
        key4 = sizePx,
    ) {
        if (uri == null) {
            value = null
            return@produceState
        }
        if (kind != MediaKind.PHOTO) delay(90L)
        value = MediaFrames.frame(context.applicationContext, uri, kind, effectiveTime, sizePx)
    }
    val image = bitmap
    if (image != null) {
        Image(
            bitmap = image.asImageBitmap(),
            contentDescription = null,
            contentScale = contentScale,
            modifier = modifier,
        )
    } else {
        Box(modifier, contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.Image,
                contentDescription = null,
                tint = placeholderTint,
                modifier = Modifier.fillMaxSize(0.38f),
            )
        }
    }
}
