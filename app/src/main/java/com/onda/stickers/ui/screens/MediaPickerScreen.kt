package com.onda.stickers.ui.screens

import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.onda.stickers.R
import com.onda.stickers.data.media.GalleryPermissions
import com.onda.stickers.data.media.MediaMime
import com.onda.stickers.data.media.MediaStoreGallery
import com.onda.stickers.domain.MediaItem
import com.onda.stickers.domain.MediaKind
import com.onda.stickers.domain.PackKind
import com.onda.stickers.state.OndaState
import com.onda.stickers.ui.components.MediaThumbnail
import com.onda.stickers.ui.components.OndaCard
import com.onda.stickers.ui.components.OndaTopBar
import com.onda.stickers.ui.components.Segmented
import com.onda.stickers.ui.components.SoftButton
import com.onda.stickers.ui.components.checkerboard
import com.onda.stickers.ui.components.ondaBackground
import com.onda.stickers.ui.theme.InterFamily
import com.onda.stickers.ui.theme.OndaCoral
import com.onda.stickers.ui.theme.OndaLabel
import com.onda.stickers.ui.theme.OndaLine
import com.onda.stickers.ui.theme.OndaType

@Composable
fun MediaPickerScreen(state: OndaState, packId: String) {
    val pack = state.pack(packId) ?: return
    val context = LocalContext.current
    val gallery = remember { MediaStoreGallery(context.applicationContext) }
    var motionTab by remember { mutableStateOf(0) } // 0 = videos, 1 = gifs

    val activeKind = when {
        pack.kind == PackKind.STATIC -> MediaKind.PHOTO
        motionTab == 0 -> MediaKind.VIDEO
        else -> MediaKind.GIF
    }

    fun hasGalleryAccess(): Boolean = GalleryPermissions.hasAccess(activeKind) { permission ->
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    var accessGranted by remember { mutableStateOf(hasGalleryAccess()) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        accessGranted = hasGalleryAccess()
    }

    var items by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }

    LaunchedEffect(activeKind) {
        val granted = hasGalleryAccess()
        accessGranted = granted
        if (!granted) {
            permissionLauncher.launch(GalleryPermissions.permissionsFor(activeKind))
        }
    }

    LaunchedEffect(activeKind, accessGranted) {
        if (!accessGranted) {
            items = emptyList()
            loading = false
            return@LaunchedEffect
        }
        loading = true
        items = gallery.load(activeKind)
        loading = false
    }

    Column(Modifier.fillMaxSize().ondaBackground().statusBarsPadding().navigationBarsPadding()) {
        OndaTopBar(
            title = stringResource(
                if (pack.kind == PackKind.STATIC) R.string.picker_title_photo else R.string.picker_title_motion,
            ),
            onBack = { state.back() },
        )
        Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 18.dp)) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(
                    if (pack.kind == PackKind.STATIC) R.string.picker_hint_photo else R.string.picker_hint_motion,
                ),
                style = OndaType.Small,
            )
            if (pack.kind == PackKind.ANIMATED) {
                Spacer(Modifier.height(10.dp))
                Segmented(
                    options = listOf(
                        stringResource(R.string.picker_tab_videos),
                        stringResource(R.string.picker_tab_gifs),
                    ),
                    selectedIndex = motionTab,
                    onSelect = { motionTab = it },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                when {
                    !accessGranted -> PermissionCard(
                        onRequest = {
                            permissionLauncher.launch(GalleryPermissions.permissionsFor(activeKind))
                        },
                    )

                    loading -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                            color = OndaCoral,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(28.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(stringResource(R.string.picker_loading), style = OndaType.Small)
                    }

                    items.isEmpty() -> GalleryEmptyCard(activeKind)

                    else -> LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(items, key = { it.id }) { media ->
                            GalleryCell(
                                media = media,
                                onClick = { state.pickMedia(pack.id, media) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(onRequest: () -> Unit) {
    OndaCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.size(64.dp).checkerboard(shape = RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = null,
                    tint = OndaLabel,
                    modifier = Modifier.fillMaxSize(0.45f),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.picker_permission_title),
                style = OndaType.CardTitle.copy(fontSize = 14.sp),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.picker_permission_body),
                style = OndaType.Small,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            SoftButton(
                text = stringResource(R.string.picker_permission_button),
                onClick = onRequest,
                icon = Icons.Rounded.Image,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun GalleryEmptyCard(kind: MediaKind) {
    OndaCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.size(64.dp).checkerboard(shape = RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = null,
                    tint = OndaLabel,
                    modifier = Modifier.fillMaxSize(0.45f),
                )
            }
            Spacer(Modifier.height(10.dp))
            val emptyTitle = when (kind) {
                MediaKind.PHOTO -> R.string.picker_empty_photos
                MediaKind.VIDEO -> R.string.picker_empty_videos
                MediaKind.GIF -> R.string.picker_empty_gifs
            }
            Text(
                text = stringResource(emptyTitle),
                style = OndaType.CardTitle.copy(fontSize = 14.sp),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.picker_empty_body),
                style = OndaType.Small,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun GalleryCell(media: MediaItem, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(shape)
            .background(Color.White)
            .border(1.dp, OndaLine, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MediaThumbnail(
            uri = media.uri,
            contentDescription = media.label,
            modifier = Modifier.fillMaxSize(),
            sizePx = 320,
        )
        val duration = MediaMime.formatDuration(media.durationMs)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(40.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xAA0B0B12)))),
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 7.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = media.label,
                style = androidx.compose.ui.text.TextStyle(
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = Color.White,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (duration != null) {
                Spacer(Modifier.width(4.dp))
                Text(
                    text = duration,
                    style = androidx.compose.ui.text.TextStyle(
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = Color.White,
                    ),
                )
            }
        }
    }
}
