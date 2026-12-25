package com.onda.stickers.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onda.stickers.R
import com.onda.stickers.domain.PackKind
import com.onda.stickers.state.OndaState
import com.onda.stickers.ui.components.OndaCard
import com.onda.stickers.ui.components.OndaTopBar
import com.onda.stickers.ui.components.Segmented
import com.onda.stickers.ui.components.checkerboard
import com.onda.stickers.ui.components.ondaBackground
import com.onda.stickers.ui.theme.OndaLabel
import com.onda.stickers.ui.theme.OndaType

@Composable
fun MediaPickerScreen(state: OndaState, packId: String) {
    val pack = state.pack(packId) ?: return
    var motionTab by remember { mutableStateOf(0) } // 0 = videos, 1 = gifs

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
                // BACKEND: Gerardo replaces this empty state with the real device gallery
                // (photos / videos / GIFs) and calls state.pickMedia(pack.id, mediaItem).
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
                        val emptyTitle = when {
                            pack.kind == PackKind.STATIC -> R.string.picker_empty_photos
                            motionTab == 0 -> R.string.picker_empty_videos
                            else -> R.string.picker_empty_gifs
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
        }
    }
}
