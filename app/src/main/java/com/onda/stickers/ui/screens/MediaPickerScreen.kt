package com.onda.stickers.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onda.stickers.R
import com.onda.stickers.domain.MediaKind
import com.onda.stickers.domain.MediaSample
import com.onda.stickers.domain.PackKind
import com.onda.stickers.domain.seedGifs
import com.onda.stickers.domain.seedPhotos
import com.onda.stickers.domain.seedVideos
import com.onda.stickers.state.OndaState
import com.onda.stickers.ui.components.OndaTopBar
import com.onda.stickers.ui.components.Segmented
import com.onda.stickers.ui.components.ondaBackground
import com.onda.stickers.ui.theme.InterFamily
import com.onda.stickers.ui.theme.OndaInk
import com.onda.stickers.ui.theme.OndaType
import com.onda.stickers.ui.theme.gradientBrush

@Composable
fun MediaPickerScreen(state: OndaState, packId: String) {
    val pack = state.pack(packId) ?: return
    var motionTab by remember { mutableStateOf(0) } // 0 = videos, 1 = gifs

    val items = when {
        pack.kind == PackKind.STATIC -> seedPhotos()
        motionTab == 0 -> seedVideos()
        else -> seedGifs()
    }

    Column(Modifier.fillMaxSize().ondaBackground().statusBarsPadding().navigationBarsPadding()) {
        OndaTopBar(
            title = stringResource(
                if (pack.kind == PackKind.STATIC) R.string.picker_title_photo else R.string.picker_title_motion,
            ),
            onBack = { state.back() },
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
        ) {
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
            Spacer(Modifier.height(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items.chunked(2).forEach { rowItems ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        rowItems.forEach { media ->
                            MediaTile(
                                media = media,
                                modifier = Modifier.weight(1f),
                                onClick = { state.pickMedia(pack.id, media) },
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.picker_demo_note),
                style = OndaType.Small,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun MediaTile(
    media: MediaSample,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .shadow(8.dp, shape, clip = false)
            .clip(shape)
            .background(gradientBrush(media.gradient))
            .clickable(onClick = onClick),
    ) {
        Text(media.emoji, fontSize = 58.sp, modifier = Modifier.align(Alignment.Center))

        // Media kind chip (top-start)
        val kindText = stringResource(
            when (media.kind) {
                MediaKind.PHOTO -> R.string.chip_photo
                MediaKind.VIDEO -> R.string.chip_video
                MediaKind.GIF -> R.string.chip_gif
            },
        )
        Text(
            text = kindText,
            style = TextStyle(
                fontFamily = InterFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 9.5.sp,
                letterSpacing = 0.5.sp,
                color = Color.White,
            ),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xCD17131F))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )

        // File name + KB chip (bottom)
        Row(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val chipBg = Color(0x8C17131F)
            val chipStyle = TextStyle(
                fontFamily = InterFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = Color.White,
            )
            Text(
                text = media.label,
                style = chipStyle,
                maxLines = 1,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clip(RoundedCornerShape(999.dp))
                    .background(chipBg)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
            Text(
                text = stringResource(R.string.picker_kb, media.stickerKb),
                style = chipStyle,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(chipBg)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}
