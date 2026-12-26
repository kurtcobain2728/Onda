package com.onda.stickers.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onda.stickers.R
import com.onda.stickers.domain.formatSeconds
import com.onda.stickers.ui.theme.BrandBrush
import com.onda.stickers.ui.theme.FredokaFamily
import com.onda.stickers.ui.theme.InterFamily
import com.onda.stickers.ui.theme.OndaBarTrack
import com.onda.stickers.ui.theme.OndaChecker
import com.onda.stickers.ui.theme.OndaChipBg
import com.onda.stickers.ui.theme.OndaCoral
import com.onda.stickers.ui.theme.OndaDisabled
import com.onda.stickers.ui.theme.OndaDisabledInk
import com.onda.stickers.ui.theme.OndaDraftBg
import com.onda.stickers.ui.theme.OndaDraftInk
import com.onda.stickers.ui.theme.OndaInk
import com.onda.stickers.ui.theme.OndaLabel
import com.onda.stickers.ui.theme.OndaLine
import com.onda.stickers.ui.theme.OndaMuted
import com.onda.stickers.ui.theme.OndaPaper
import com.onda.stickers.ui.theme.OndaSegmentIdle
import com.onda.stickers.ui.theme.OndaSoft
import com.onda.stickers.ui.theme.OndaTealGradient
import com.onda.stickers.ui.theme.OndaType
import kotlin.math.roundToInt

/** Warm paper background with soft radial tints, like the README mockups. */
fun Modifier.ondaBackground(): Modifier = this
    .background(OndaPaper)
    .drawBehind {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFE7C7), Color(0x00FFE7C7)),
                center = Offset(size.width * 0.9f, 0f),
                radius = size.width * 1.05f,
            ),
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFE4DC), Color(0x00FFE4DC)),
                center = Offset(0f, size.height * 0.06f),
                radius = size.width * 0.9f,
            ),
        )
    }

@Composable
fun BrandGlyph(size: Dp = 34.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawRoundRect(
            brush = BrandBrush,
            cornerRadius = CornerRadius(w * 0.32f, w * 0.32f),
        )
        val barW = w * 0.094f
        val gap = w * 0.07f
        val fractions = listOf(0.21f, 0.38f, 0.53f, 0.38f, 0.21f)
        val total = 5 * barW + 4 * gap
        var x = (w - total) / 2f
        fractions.forEach { fraction ->
            val bh = h * fraction
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(x, (h - bh) / 2f),
                size = Size(barW, bh),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )
            x += barW + gap
        }
    }
}

@Composable
fun Wordmark(
    color: Color = OndaInk,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 26.sp,
) {
    Text(
        text = "onda",
        style = OndaType.Wordmark.copy(color = color, fontSize = fontSize),
        modifier = modifier,
    )
}

fun Modifier.checkerboard(
    cell: Dp = 14.dp,
    shape: Shape = RoundedCornerShape(16.dp),
): Modifier = this
    .clip(shape)
    .drawBehind {
        drawRect(Color(0xFFFFFDF9))
        val c = cell.toPx().coerceAtLeast(1f)
        var y = 0f
        var row = 0
        while (y < size.height) {
            var x = 0f
            var col = 0
            while (x < size.width) {
                if ((row + col) % 2 == 0) {
                    drawRect(
                        color = OndaChecker,
                        topLeft = Offset(x, y),
                        size = Size(minOf(c, size.width - x), minOf(c, size.height - y)),
                    )
                }
                x += c
                col++
            }
            y += c
            row++
        }
    }

@Composable
fun OndaCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    background: Color = Color.White,
    borderColor: Color = OndaLine,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .shadow(10.dp, shape, clip = false)
            .clip(shape)
            .background(background)
            .border(1.dp, borderColor, shape),
    ) {
        Box(Modifier.padding(contentPadding)) { content() }
    }
}

/** Brand filler shown wherever a pack/sticker preview still has no artwork. */
@Composable
fun PackPlaceholder(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    artPath: String? = null,
) {
    Box(
        modifier = modifier.clip(shape).background(BrandBrush),
        contentAlignment = Alignment.Center,
    ) {
        ArtworkImage(
            path = artPath,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
            fallback = {
                Icon(
                    imageVector = Icons.Rounded.EmojiEmotions,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.fillMaxSize(0.46f),
                )
            },
        )
    }
}

@Composable
fun SpeakerBadge(modifier: Modifier = Modifier, size: Dp = 22.dp) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(OndaTealGradient)
            .border(2.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.VolumeUp,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(size * 0.58f),
        )
    }
}

@Composable
fun StickerTile(
    hasSound: Boolean,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    badgeSize: Dp = 22.dp,
    artPath: String? = null,
    onClick: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .checkerboard(cell = 14.dp, shape = shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        ArtworkImage(
            path = artPath,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
            fallback = {
                Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = null,
                    tint = OndaLabel,
                    modifier = Modifier.fillMaxSize(0.40f),
                )
            },
        )
        if (hasSound) {
            SpeakerBadge(
                modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp),
                size = badgeSize,
            )
        }
    }
}

@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 54.dp,
    textStyle: TextStyle = OndaType.Button,
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .then(
                if (enabled) {
                    Modifier.shadow(
                        elevation = 12.dp,
                        shape = shape,
                        clip = false,
                        ambientColor = OndaCoral,
                        spotColor = OndaCoral,
                    )
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .background(if (enabled) BrandBrush else SolidColor(OndaDisabled))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = textStyle.copy(color = if (enabled) Color.White else OndaDisabledInk),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun SoftButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .height(46.dp)
            .clip(shape)
            .background(Color.White)
            .border(1.dp, OndaLine, shape)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val tint = if (enabled) OndaInk else OndaDisabledInk
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            style = TextStyle(
                fontFamily = InterFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.5.sp,
                color = tint,
            ),
        )
    }
}

@Composable
fun GhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = OndaMuted,
) {
    Box(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = OndaType.LinkBold.copy(color = color), textAlign = TextAlign.Center)
    }
}

@Composable
fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    background: Color = OndaSoft,
    tint: Color = OndaInk,
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(background)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(iconSize))
    }
}

@Composable
fun Segmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier.clip(RoundedCornerShape(999.dp)).background(OndaDraftBg).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .then(if (selected) Modifier.background(Color.White) else Modifier)
                    .clickable(enabled = enabled) { onSelect(index) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    text = label,
                    style = TextStyle(
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = if (selected) OndaInk else OndaSegmentIdle,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun PillTag(
    text: String,
    background: Color,
    foreground: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.clip(RoundedCornerShape(999.dp)).background(background).padding(horizontal = 9.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            maxLines = 1,
            style = TextStyle(
                fontFamily = InterFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 10.5.sp,
                color = foreground,
            ),
        )
    }
}

@Composable
fun StepPill(text: String, modifier: Modifier = Modifier) {
    PillTag(text = text, background = OndaDraftBg, foreground = OndaDraftInk, modifier = modifier)
}

@Composable
fun MeterBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    brush: Brush = BrandBrush,
    background: Color = OndaBarTrack,
    height: Dp = 8.dp,
) {
    val clamped = fraction.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(999.dp))
            .background(background),
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(brush),
            )
        }
    }
}

@Composable
fun Chip(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.clip(RoundedCornerShape(999.dp)).background(OndaChipBg).padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        Text(text, style = OndaType.Chip, maxLines = 1)
    }
}

@Composable
fun OndaTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    titleTrailing: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    titleStyle: TextStyle = OndaType.ScreenTitle,
) {
    Box(modifier.fillMaxWidth().height(48.dp).padding(horizontal = 20.dp)) {
        if (onBack != null) {
            RoundIconButton(
                icon = Icons.Rounded.ChevronLeft,
                contentDescription = stringResource(R.string.cd_back),
                onClick = onBack,
                modifier = Modifier.align(Alignment.CenterStart),
            )
        }
        Row(
            modifier = Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, style = titleStyle, maxLines = 1)
            titleTrailing?.invoke()
        }
        if (trailing != null) {
            Box(Modifier.align(Alignment.CenterEnd)) { trailing() }
        }
    }
}

@Composable
fun TipCard(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    emoji: String? = null,
    icon: ImageVector? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(Color(0xFFFFF3E2), Color(0xFFFFEFE0))))
            .border(1.dp, Color(0xFFFBE3C6), RoundedCornerShape(20.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier.size(28.dp).clip(RoundedCornerShape(10.dp)).background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            if (emoji != null) {
                Text(emoji, fontSize = 14.sp)
            } else if (icon != null) {
                Icon(icon, contentDescription = null, tint = Color(0xFFB58A4E), modifier = Modifier.size(15.dp))
            }
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                text = title,
                style = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = OndaInk),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = body,
                style = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 11.5.sp, lineHeight = 16.sp, color = Color(0xFF8A6B4A)),
            )
        }
    }
}

@Composable
fun InfoNote(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(Color(0xFFFFF3E2), Color(0xFFFFEFE0))))
            .border(1.dp, Color(0xFFFBE3C6), RoundedCornerShape(18.dp))
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = Icons.Rounded.Info,
            contentDescription = null,
            tint = Color(0xFFB58A4E),
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(9.dp))
        Text(
            text = text,
            style = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 11.5.sp, lineHeight = 16.sp, color = Color(0xFF7D6244)),
        )
    }
}

@Composable
fun OndaTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    maxLength: Int? = null,
) {
    val shape = RoundedCornerShape(16.dp)
    BasicTextField(
        value = value,
        onValueChange = { next -> onValueChange(if (maxLength != null) next.take(maxLength) else next) },
        singleLine = true,
        textStyle = OndaType.FieldText,
        cursorBrush = SolidColor(OndaCoral),
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFFFBF8F2))
            .border(1.dp, OndaLine, shape)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) {
                    Text(placeholder, style = OndaType.Body.copy(fontSize = 14.sp))
                }
                inner()
            }
        },
    )
}

@Composable
fun StickerTextOverlay(text: String, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Text(
            text = text,
            maxLines = 2,
            textAlign = TextAlign.Center,
            style = TextStyle(
                fontFamily = FredokaFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                drawStyle = Stroke(width = 6f, join = StrokeJoin.Round),
                color = OndaInk,
            ),
        )
        Text(
            text = text,
            maxLines = 2,
            textAlign = TextAlign.Center,
            style = TextStyle(
                fontFamily = FredokaFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = Color.White,
            ),
        )
    }
}

@Composable
fun DoodleOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val strokeWidth = 5.dp.toPx()
        val path = Path().apply {
            moveTo(w * 0.62f, h * 0.34f)
            cubicTo(w * 0.72f, h * 0.18f, w * 0.86f, h * 0.20f, w * 0.88f, h * 0.32f)
            cubicTo(w * 0.90f, h * 0.44f, w * 0.76f, h * 0.48f, w * 0.70f, h * 0.38f)
        }
        drawPath(
            path = path,
            color = OndaCoral,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        val cx = w * 0.55f
        val cy = h * 0.20f
        val r = w * 0.035f
        drawLine(OndaCoral, Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
        drawLine(OndaCoral, Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
    }
}

@Composable
private fun TrimHandle(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .size(width = 16.dp, height = 46.dp)
            .shadow(6.dp, shape, clip = false, ambientColor = OndaInk, spotColor = OndaInk)
            .clip(shape)
            .background(Color.White)
            .border(1.5.dp, Color(0xFFFF7A2F), shape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(width = 6.dp, height = 16.dp)) {
            val sw = 1.5.dp.toPx()
            drawLine(Color(0xFFFF7A2F), Offset(0f, 0f), Offset(0f, size.height), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(Color(0xFFFF7A2F), Offset(size.width, 0f), Offset(size.width, size.height), strokeWidth = sw, cap = StrokeCap.Round)
        }
    }
}

@Composable
fun FilmstripTrimmer(
    start: Float,
    end: Float,
    max: Float,
    onStartDrag: (Float) -> Unit,
    onEndDrag: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    frames: List<ImageBitmap> = emptyList(),
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val fullWidth = maxWidth
        val halfHandlePx = with(density) { 8.dp.roundToPx() }
        val startFrac = (start / max).coerceIn(0f, 1f)
        val endFrac = (end / max).coerceIn(0f, 1f)
        val currentStartDrag by rememberUpdatedState(onStartDrag)
        val currentEndDrag by rememberUpdatedState(onEndDrag)

        Column(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(72.dp)) {
                Row(
                    modifier = Modifier.align(Alignment.Center).fillMaxWidth().height(62.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    repeat(6) { index ->
                        val t = (index + 0.5f) / 6f
                        val selected = t in startFrac..endFrac
                        val frame = frames.getOrNull(index)
                        if (frame != null) {
                            Image(
                                bitmap = frame,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(10.dp))
                                    .alpha(if (selected) 1f else 0.34f),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .checkerboard(cell = 10.dp, shape = RoundedCornerShape(10.dp))
                                    .alpha(if (selected) 1f else 0.34f),
                            )
                        }
                    }
                }
                Canvas(Modifier.fillMaxSize()) {
                    val left = startFrac * size.width
                    val right = endFrac * size.width
                    val top = 3.dp.toPx()
                    val heightPx = size.height - 6.dp.toPx()
                    drawRoundRect(
                        color = Color(0xFFFF7A2F),
                        topLeft = Offset(left, top),
                        size = Size((right - left).coerceAtLeast(2.dp.toPx()), heightPx),
                        cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                        style = Stroke(width = 2.5.dp.toPx()),
                    )
                }
                TrimHandle(
                    Modifier
                        .align(Alignment.CenterStart)
                        .offset { IntOffset((startFrac * widthPx).roundToInt() - halfHandlePx, 0) }
                        .then(
                            if (enabled) {
                                Modifier.pointerInput(max) {
                                    detectDragGestures { change, drag ->
                                        change.consume()
                                        currentStartDrag(drag.x / widthPx * max)
                                    }
                                }
                            } else {
                                Modifier
                            },
                        ),
                )
                TrimHandle(
                    Modifier
                        .align(Alignment.CenterStart)
                        .offset { IntOffset((endFrac * widthPx).roundToInt() - halfHandlePx, 0) }
                        .then(
                            if (enabled) {
                                Modifier.pointerInput(max) {
                                    detectDragGestures { change, drag ->
                                        change.consume()
                                        currentEndDrag(drag.x / widthPx * max)
                                    }
                                }
                            } else {
                                Modifier
                            },
                        ),
                )
            }
            val maxLabelX = (fullWidth - 52.dp).coerceAtLeast(0.dp)
            Box(Modifier.fillMaxWidth().height(16.dp)) {
                val labelStyle = TextStyle(
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp,
                    color = OndaSegmentIdle,
                )
                Text(
                    text = formatSeconds(start),
                    modifier = Modifier
                        .offset(x = (fullWidth * startFrac - 26.dp).coerceIn(0.dp, maxLabelX))
                        .width(52.dp),
                    textAlign = TextAlign.Center,
                    style = labelStyle,
                )
                Text(
                    text = formatSeconds(end),
                    modifier = Modifier
                        .offset(x = (fullWidth * endFrac - 26.dp).coerceIn(0.dp, maxLabelX))
                        .width(52.dp),
                    textAlign = TextAlign.Center,
                    style = labelStyle,
                )
            }
        }
    }
}

/**
 * Trims an audio clip on a 0..[max] timeline. [amplitudes] (0..1 peaks) come from
 * the backend; while the list is empty the track shows a flat placeholder line.
 */
@Composable
fun WaveformTrimmer(
    start: Float,
    end: Float,
    max: Float,
    onStartDrag: (Float) -> Unit,
    onEndDrag: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    amplitudes: List<Float> = emptyList(),
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val fullWidth = maxWidth
        val halfHandlePx = with(density) { 8.dp.roundToPx() }
        val startFrac = (start / max).coerceIn(0f, 1f)
        val endFrac = (end / max).coerceIn(0f, 1f)
        val currentStartDrag by rememberUpdatedState(onStartDrag)
        val currentEndDrag by rememberUpdatedState(onEndDrag)

        Column(Modifier.fillMaxWidth()) {
            val maxLabelX = (fullWidth - 52.dp).coerceAtLeast(0.dp)
            Box(Modifier.fillMaxWidth().height(18.dp)) {
                val labelStyle = TextStyle(
                    fontFamily = InterFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp,
                    color = OndaSegmentIdle,
                )
                Text(
                    text = formatSeconds(start),
                    modifier = Modifier
                        .offset(x = (fullWidth * startFrac - 26.dp).coerceIn(0.dp, maxLabelX))
                        .width(52.dp),
                    textAlign = TextAlign.Center,
                    style = labelStyle,
                )
                Text(
                    text = formatSeconds(end),
                    modifier = Modifier
                        .offset(x = (fullWidth * endFrac - 26.dp).coerceIn(0.dp, maxLabelX))
                        .width(52.dp),
                    textAlign = TextAlign.Center,
                    style = labelStyle,
                )
            }
            Box(Modifier.fillMaxWidth().height(118.dp)) {
                Box(
                    modifier = Modifier
                        .offset(x = fullWidth * startFrac)
                        .width((fullWidth * (endFrac - startFrac)).coerceAtLeast(0.dp))
                        .fillMaxHeight()
                        .padding(vertical = 8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x14FF7A2F)),
                )
                Canvas(Modifier.fillMaxSize().padding(vertical = 8.dp)) {
                    val mid = size.height / 2f
                    if (amplitudes.isEmpty()) {
                        drawLine(
                            color = Color(0xFFE6DCCE),
                            start = Offset(0f, mid),
                            end = Offset(size.width, mid),
                            strokeWidth = 3.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                        return@Canvas
                    }
                    val n = amplitudes.size
                    val gap = 2.4.dp.toPx()
                    val barW = ((size.width - gap * (n - 1)) / n).coerceAtLeast(1f)
                    val corner = CornerRadius(barW / 2f, barW / 2f)
                    amplitudes.forEachIndexed { index, fraction ->
                        val h = (size.height * 0.86f) * fraction.coerceIn(0.05f, 1f)
                        drawRoundRect(
                            color = Color(0xFFE6DCCE),
                            topLeft = Offset(index * (barW + gap), mid - h / 2f),
                            size = Size(barW, h),
                            cornerRadius = corner,
                        )
                    }
                    val left = startFrac * size.width
                    val right = endFrac * size.width
                    clipRect(left = left, top = 0f, right = right, bottom = size.height) {
                        amplitudes.forEachIndexed { index, fraction ->
                            val h = (size.height * 0.86f) * fraction.coerceIn(0.05f, 1f)
                            drawRoundRect(
                                brush = Brush.verticalGradient(listOf(Color(0xFFFFA11E), Color(0xFFFF5C39))),
                                topLeft = Offset(index * (barW + gap), mid - h / 2f),
                                size = Size(barW, h),
                                cornerRadius = corner,
                            )
                        }
                    }
                }
                TrimHandle(
                    Modifier
                        .align(Alignment.CenterStart)
                        .offset { IntOffset((startFrac * widthPx).roundToInt() - halfHandlePx, 0) }
                        .then(
                            if (enabled) {
                                Modifier.pointerInput(max) {
                                    detectDragGestures { change, drag ->
                                        change.consume()
                                        currentStartDrag(drag.x / widthPx * max)
                                    }
                                }
                            } else {
                                Modifier
                            },
                        ),
                )
                TrimHandle(
                    Modifier
                        .align(Alignment.CenterStart)
                        .offset { IntOffset((endFrac * widthPx).roundToInt() - halfHandlePx, 0) }
                        .then(
                            if (enabled) {
                                Modifier.pointerInput(max) {
                                    detectDragGestures { change, drag ->
                                        change.consume()
                                        currentEndDrag(drag.x / widthPx * max)
                                    }
                                }
                            } else {
                                Modifier
                            },
                        ),
                )
            }
        }
    }
}
