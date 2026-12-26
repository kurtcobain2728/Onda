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
import com.onda.stickers.data.media.MediaImages
import com.onda.stickers.ui.theme.OndaLabel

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
