package com.onda.stickers.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onda.stickers.R
import com.onda.stickers.domain.PackKind
import com.onda.stickers.domain.StickerPack
import com.onda.stickers.domain.artworkPath
import com.onda.stickers.domain.soundCount
import com.onda.stickers.state.OndaState
import com.onda.stickers.ui.components.BrandGlyph
import com.onda.stickers.ui.components.GradientButton
import com.onda.stickers.ui.components.OndaCard
import com.onda.stickers.ui.components.PackPlaceholder
import com.onda.stickers.ui.components.PillTag
import com.onda.stickers.ui.components.RoundIconButton
import com.onda.stickers.ui.components.TipCard
import com.onda.stickers.ui.components.Wordmark
import com.onda.stickers.ui.components.checkerboard
import com.onda.stickers.ui.components.ondaBackground
import com.onda.stickers.ui.theme.BrandBrush
import com.onda.stickers.ui.theme.InterFamily
import com.onda.stickers.ui.theme.OndaDraftBg
import com.onda.stickers.ui.theme.OndaDraftInk
import com.onda.stickers.ui.theme.OndaLabel
import com.onda.stickers.ui.theme.OndaLine
import com.onda.stickers.ui.theme.OndaMuted
import com.onda.stickers.ui.theme.OndaTealInk
import com.onda.stickers.ui.theme.OndaTealSoft
import com.onda.stickers.ui.theme.OndaType

@Composable
fun HomeScreen(state: OndaState) {
    Box(Modifier.fillMaxSize().ondaBackground()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(bottom = 116.dp),
        ) {
            item { HomeHeader(state) }
            if (state.loading && state.packs.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = Color(0xFFFF5C39),
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            } else if (state.packs.isEmpty()) {
                item {
                    HomeEmptyCard(
                        onCreate = state::openNewPack,
                        modifier = Modifier.padding(horizontal = 18.dp).padding(top = 10.dp),
                    )
                }
            } else {
                item {
                    Text(
                        text = stringResource(R.string.home_your_packs),
                        style = OndaType.Label,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp),
                    )
                }
                items(state.packs, key = { it.id }) { pack ->
                    PackCard(
                        pack = pack,
                        onClick = { state.openPack(pack.id) },
                        modifier = Modifier.padding(horizontal = 18.dp).padding(bottom = 10.dp),
                    )
                }
            }
            item {
                TipCard(
                    title = stringResource(R.string.home_tip_title),
                    body = stringResource(R.string.home_tip_body),
                    emoji = "🎵",
                    modifier = Modifier.padding(horizontal = 18.dp).padding(top = 12.dp),
                )
            }
            item {
                Row(
                    modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = OndaMuted,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.home_footer_note),
                        style = OndaType.Small.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }

        // Floating action button: new pack
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 20.dp, bottom = 22.dp)
                .size(58.dp)
                .shadow(12.dp, CircleShape, clip = false, ambientColor = Color(0xFFFF5C39), spotColor = Color(0xFFFF5C39))
                .clip(CircleShape)
                .background(BrandBrush)
                .clickable(onClick = state::openNewPack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.cd_new_pack),
                tint = Color.White,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

@Composable
private fun HomeHeader(state: OndaState) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrandGlyph(size = 34.dp)
                Spacer(Modifier.width(9.dp))
                Wordmark()
            }
            RoundIconButton(
                icon = Icons.Rounded.MoreVert,
                contentDescription = stringResource(R.string.cd_more_options),
                onClick = state::openAbout,
            )
        }
        Column(Modifier.padding(start = 22.dp, end = 22.dp, top = 14.dp)) {
            val line1 = stringResource(R.string.home_hero_line1)
            val prefix = stringResource(R.string.home_hero_prefix)
            val accent = stringResource(R.string.home_hero_accent)
            Column {
                Text(line1, style = OndaType.Hero)
                Text(
                    text = buildAnnotatedString {
                        append(prefix)
                        withStyle(SpanStyle(brush = BrandBrush)) { append(accent) }
                    },
                    style = OndaType.Hero,
                )
                Spacer(Modifier.height(9.dp))
                Text(
                    text = stringResource(R.string.home_subtitle),
                    style = OndaType.Body,
                    modifier = Modifier.widthIn(max = 312.dp),
                )
            }
        }
    }
}

@Composable
private fun HomeEmptyCard(
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OndaCard(modifier = modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.size(64.dp).checkerboard(shape = RoundedCornerShape(20.dp)),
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
            Text(
                text = stringResource(R.string.home_empty_title),
                style = OndaType.CardTitle.copy(fontSize = 14.sp),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.home_empty_body),
                style = OndaType.Small,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))
            GradientButton(
                text = stringResource(R.string.home_empty_cta),
                onClick = onCreate,
                height = 50.dp,
            )
        }
    }
}

@Composable
private fun PackCard(
    pack: StickerPack,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(22.dp)
    val sounds = pack.soundCount()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(8.dp, shape, clip = false)
            .clip(shape)
            .background(Color.White)
            .border(1.dp, OndaLine, shape)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PackPlaceholder(modifier = Modifier.size(58.dp), artPath = pack.artworkPath())
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(pack.name, style = OndaType.PackName, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(
                    R.string.pack_meta,
                    stringResource(kindLabel(pack.kind)),
                    pack.stickers.size,
                ),
                style = OndaType.Meta,
            )
            Spacer(Modifier.height(3.dp))
            when {
                sounds > 0 -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.VolumeUp,
                        contentDescription = null,
                        tint = OndaTealInk,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.pack_sound_count, sounds),
                        style = TextStyle(
                            fontFamily = InterFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = OndaTealInk,
                        ),
                    )
                }
                pack.stickers.isEmpty() -> Text(
                    text = stringResource(R.string.pack_empty_label),
                    style = TextStyle(
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        color = OndaLabel,
                    ),
                )
                else -> Text(
                    text = stringResource(R.string.pack_no_sound),
                    style = TextStyle(
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        color = OndaLabel,
                    ),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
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

private fun kindLabel(kind: PackKind): Int =
    if (kind == PackKind.ANIMATED) R.string.pack_kind_animated else R.string.pack_kind_static
