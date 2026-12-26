package com.onda.stickers.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onda.stickers.R
import com.onda.stickers.domain.PackKind
import com.onda.stickers.domain.WaRules
import com.onda.stickers.domain.artworkPath
import com.onda.stickers.domain.canAddSticker
import com.onda.stickers.domain.canAddToWhatsApp
import com.onda.stickers.domain.soundCount
import com.onda.stickers.state.OndaState
import com.onda.stickers.ui.components.GradientButton
import com.onda.stickers.ui.components.InfoNote
import com.onda.stickers.ui.components.MeterBar
import com.onda.stickers.ui.components.OndaCard
import com.onda.stickers.ui.components.OndaTopBar
import com.onda.stickers.ui.components.PackPlaceholder
import com.onda.stickers.ui.components.PillTag
import com.onda.stickers.ui.components.RoundIconButton
import com.onda.stickers.ui.components.SoftButton
import com.onda.stickers.ui.components.StickerTile
import com.onda.stickers.ui.components.checkerboard
import com.onda.stickers.ui.components.ondaBackground
import com.onda.stickers.ui.theme.OndaDraftBg
import com.onda.stickers.ui.theme.OndaDraftInk
import com.onda.stickers.ui.theme.OndaLabel
import com.onda.stickers.ui.theme.OndaLine
import com.onda.stickers.ui.theme.OndaPaper
import com.onda.stickers.ui.theme.OndaTealInk
import com.onda.stickers.ui.theme.OndaTealSoft
import com.onda.stickers.ui.theme.OndaType

@Composable
fun PackDetailScreen(state: OndaState, packId: String) {
    val pack = state.pack(packId)
    if (pack == null) {
        LaunchedEffect(Unit) { state.back() }
        return
    }
    var menuOpen by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().ondaBackground()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 150.dp),
        ) {
            OndaTopBar(
                title = pack.name,
                onBack = { state.back() },
                titleTrailing = {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.menu_rename),
                        tint = OndaDraftInk,
                        modifier = Modifier.size(14.dp).clickable { state.openRename(pack.id) },
                    )
                },
                trailing = {
                    Box {
                        RoundIconButton(
                            icon = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.cd_more_options),
                            onClick = { menuOpen = true },
                        )
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                            containerColor = Color.White,
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_rename), style = OndaType.CardTitle) },
                                onClick = {
                                    menuOpen = false
                                    state.openRename(pack.id)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_about), style = OndaType.CardTitle) },
                                onClick = {
                                    menuOpen = false
                                    state.openAbout()
                                },
                            )
                        }
                    }
                },
            )

            // Pack summary
            OndaCard(
                modifier = Modifier.padding(horizontal = 18.dp).padding(top = 8.dp).fillMaxWidth(),
                contentPadding = PaddingValues(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PackPlaceholder(
                        modifier = Modifier.size(62.dp),
                        shape = RoundedCornerShape(18.dp),
                        artPath = pack.artworkPath(),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(
                                if (pack.kind == PackKind.ANIMATED) R.string.detail_pack_animated else R.string.detail_pack_static,
                            ),
                            style = OndaType.CardTitle.copy(fontSize = 14.sp),
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(
                                R.string.detail_meta,
                                pack.stickers.size,
                                WaRules.MAX_STICKERS,
                                pack.soundCount(),
                            ),
                            style = OndaType.Meta,
                        )
                        Spacer(Modifier.height(8.dp))
                        MeterBar(
                            fraction = pack.stickers.size.toFloat() / WaRules.MAX_STICKERS,
                            height = 6.dp,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    if (pack.inWhatsApp) {
                        PillTag(
                            text = stringResource(R.string.pack_status_in_whatsapp),
                            background = OndaTealSoft,
                            foreground = OndaTealInk,
                        )
                    } else {
                        PillTag(
                            text = stringResource(R.string.pack_status_draft),
                            background = OndaDraftBg,
                            foreground = OndaDraftInk,
                        )
                    }
                }
            }

            // Sticker grid header
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.detail_stickers_label), style = OndaType.Label)
                val sounds = pack.soundCount()
                if (sounds > 0) {
                    Text(
                        text = stringResource(R.string.detail_sounds_on, sounds),
                        style = OndaType.Label.copy(color = Color(0xFFC4B9D3)),
                    )
                }
            }

            if (pack.stickers.isEmpty()) {
                EmptyPackCard(
                    onAdd = { state.startAddingSticker(pack.id) },
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
            } else {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    pack.stickers.chunked(4).forEach { rowItems ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            rowItems.forEach { sticker ->
                                StickerTile(
                                    hasSound = sticker.hasSound,
                                    artPath = sticker.artPath,
                                    modifier = Modifier.weight(1f).aspectRatio(1f),
                                    onClick = { state.openSticker(pack.id, sticker.id) },
                                )
                            }
                            repeat(4 - rowItems.size) {
                                Spacer(Modifier.weight(1f).aspectRatio(1f))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Box(Modifier.padding(horizontal = 18.dp)) {
                    SoftButton(
                        text = stringResource(R.string.detail_add_sticker),
                        onClick = { state.startAddingSticker(pack.id) },
                        icon = Icons.Rounded.Add,
                        enabled = pack.canAddSticker(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (!pack.canAddSticker()) {
                    Text(
                        text = stringResource(R.string.detail_limit_reached),
                        style = OndaType.Small,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp),
                    )
                }
            }

            InfoNote(
                text = stringResource(R.string.detail_note),
                modifier = Modifier.padding(horizontal = 18.dp).padding(top = 12.dp),
            )
        }

        // Sticky bottom CTA
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0x00FFFDF9), OndaPaper, OndaPaper)))
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(top = 18.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val canAdd = pack.canAddToWhatsApp()
            GradientButton(
                text = stringResource(
                    if (pack.inWhatsApp) R.string.detail_in_whatsapp else R.string.detail_add_to_whatsapp,
                ),
                onClick = { state.openWhatsAppConfirm(pack.id) },
                enabled = canAdd && !pack.inWhatsApp,
            )
            Spacer(Modifier.height(8.dp))
            val caption = when {
                pack.inWhatsApp -> stringResource(R.string.detail_caption_in_whatsapp)
                !canAdd -> stringResource(
                    R.string.detail_caption_min,
                    WaRules.MIN_STICKERS - pack.stickers.size,
                )
                else -> stringResource(R.string.detail_caption_add)
            }
            Text(caption, style = OndaType.Small, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun EmptyPackCard(onAdd: () -> Unit, modifier: Modifier = Modifier) {
    OndaCard(modifier = modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.size(64.dp).checkerboard(shape = RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.EmojiEmotions,
                    contentDescription = null,
                    tint = OndaLabel,
                    modifier = Modifier.fillMaxSize(0.45f),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.detail_empty_title), style = OndaType.CardTitle.copy(fontSize = 14.sp))
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.detail_empty_body),
                style = OndaType.Small,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            SoftButton(
                text = stringResource(R.string.detail_add_sticker),
                onClick = onAdd,
                icon = Icons.Rounded.Add,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
