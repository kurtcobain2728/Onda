package com.onda.stickers.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onda.stickers.R
import com.onda.stickers.data.media.AudioPreviewPlayer
import com.onda.stickers.data.media.AudioWaveform
import com.onda.stickers.data.media.MediaFiles
import com.onda.stickers.data.media.MediaFrames
import com.onda.stickers.domain.FrameMode
import com.onda.stickers.domain.MediaKind
import com.onda.stickers.domain.OndaToast
import com.onda.stickers.domain.SoundSource
import com.onda.stickers.domain.StickerDraft
import com.onda.stickers.domain.WaRules
import com.onda.stickers.domain.oneDecimal
import com.onda.stickers.domain.sanitizeTrim
import com.onda.stickers.state.OndaState
import com.onda.stickers.ui.TextOverlayDialog
import com.onda.stickers.ui.components.Chip
import com.onda.stickers.ui.components.DoodleOverlay
import com.onda.stickers.ui.components.EditorFrame
import com.onda.stickers.ui.components.FilmstripTrimmer
import com.onda.stickers.ui.components.GhostButton
import com.onda.stickers.ui.components.GradientButton
import com.onda.stickers.ui.components.OndaCard
import com.onda.stickers.ui.components.OndaTopBar
import com.onda.stickers.ui.components.PillTag
import com.onda.stickers.ui.components.Segmented
import com.onda.stickers.ui.components.StepPill
import com.onda.stickers.ui.components.StickerTextOverlay
import com.onda.stickers.ui.components.WaveformTrimmer
import com.onda.stickers.ui.components.checkerboard
import com.onda.stickers.ui.components.ondaBackground
import com.onda.stickers.ui.theme.BrandBrush
import com.onda.stickers.ui.theme.InterFamily
import com.onda.stickers.ui.theme.OndaCoral
import com.onda.stickers.ui.theme.OndaDraftBg
import com.onda.stickers.ui.theme.OndaDraftInk
import com.onda.stickers.ui.theme.OndaInk
import com.onda.stickers.ui.theme.OndaLabel
import com.onda.stickers.ui.theme.OndaLine
import com.onda.stickers.ui.theme.OndaMuted
import com.onda.stickers.ui.theme.OndaPaper
import com.onda.stickers.ui.theme.OndaTeal
import com.onda.stickers.ui.theme.OndaTealInk
import com.onda.stickers.ui.theme.OndaTealSoft
import com.onda.stickers.ui.theme.OndaType
import kotlinx.coroutines.delay

@Composable
fun EditorScreen(state: OndaState, packId: String, step: Int) {
    val draft = state.draft
    if (draft == null) {
        LaunchedEffect(Unit) { state.back() }
        return
    }
    if (step == 1) {
        FrameEditorScreen(state, packId, draft)
    } else {
        SoundEditorScreen(state, packId, draft)
    }
}

@Composable
private fun FrameEditorScreen(state: OndaState, packId: String, draft: StickerDraft) {
    val animated = draft.media.kind != MediaKind.PHOTO
    var showTextDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val mediaUri = draft.media.uri
    val mediaKind = draft.media.kind
    val filmstripFrames by produceState<List<ImageBitmap>>(
        initialValue = emptyList(),
        key1 = mediaUri,
        key2 = mediaKind,
        key3 = draft.media.durationMs,
    ) {
        value = if (mediaUri != null && mediaKind != MediaKind.PHOTO) {
            MediaFrames.filmstrip(
                context = context.applicationContext,
                uri = mediaUri,
                kind = mediaKind,
                durationMs = draft.media.durationMs,
                count = 6,
                sizePx = 160,
            ).map { it.asImageBitmap() }
        } else {
            emptyList()
        }
    }

    Box(Modifier.fillMaxSize().ondaBackground().statusBarsPadding().navigationBarsPadding()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 132.dp),
        ) {
            OndaTopBar(
                title = stringResource(
                    if (animated) R.string.editor_title_animated else R.string.editor_title_photo,
                ),
                onBack = { state.back() },
                trailing = { StepPill(stringResource(R.string.editor_step, 1, 2)) },
            )

            // Preview canvas (backend will draw the real frame here)
            Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(244.dp)
                        .checkerboard(cell = 22.dp, shape = RoundedCornerShape(30.dp))
                        .border(1.dp, OndaLine, RoundedCornerShape(30.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    EditorFrame(
                        uri = draft.media.uri,
                        kind = draft.media.kind,
                        timeMs = (draft.clipStart * 1000f).toLong(),
                        sizePx = 512,
                        contentScale = if (draft.frameMode == FrameMode.FILL) ContentScale.Crop else ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (draft.doodle) {
                        DoodleOverlay(Modifier.matchParentSize())
                    }
                    Text(
                        text = stringResource(
                            when (draft.media.kind) {
                                MediaKind.PHOTO -> R.string.chip_photo
                                MediaKind.VIDEO -> R.string.chip_video
                                MediaKind.GIF -> R.string.chip_gif
                            },
                        ),
                        style = TextStyle(
                            fontFamily = InterFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 10.sp,
                            letterSpacing = 0.6.sp,
                            color = Color.White,
                        ),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xC617131F))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                    Text(
                        text = stringResource(R.string.chip_size),
                        style = TextStyle(
                            fontFamily = InterFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 10.sp,
                            color = OndaInk,
                        ),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xE6FFFFFF))
                            .border(1.dp, OndaLine, RoundedCornerShape(999.dp))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                    draft.textOverlay?.let { overlay ->
                        StickerTextOverlay(
                            text = overlay,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(start = 14.dp, end = 14.dp, bottom = 42.dp)
                                .fillMaxWidth(),
                        )
                    }
                }
            }

            // Frame mode
            Box(Modifier.fillMaxWidth().padding(top = 12.dp), contentAlignment = Alignment.Center) {
                Segmented(
                    options = listOf(
                        stringResource(R.string.frame_fit),
                        stringResource(R.string.frame_fill),
                        stringResource(R.string.frame_cutout),
                    ),
                    selectedIndex = draft.frameMode.ordinal,
                    onSelect = { index ->
                        state.updateDraft { it.copy(frameMode = FrameMode.entries[index]) }
                    },
                )
            }

            // Clip trim (animated stickers only)
            if (animated) {
                OndaCard(
                    modifier = Modifier.padding(horizontal = 18.dp).padding(top = 12.dp).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(R.string.clip_card_title), style = OndaType.CardTitle)
                            PillTag(
                                text = stringResource(R.string.clip_selected, oneDecimal(draft.clipSeconds)),
                                background = OndaTealSoft,
                                foreground = OndaTealInk,
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(stringResource(R.string.clip_hint), style = OndaType.Small)
                        Spacer(Modifier.height(4.dp))
                        FilmstripTrimmer(
                            start = draft.clipStart,
                            end = draft.clipEnd,
                            max = WaRules.MAX_CLIP_SECONDS,
                            onStartDrag = { delta ->
                                state.updateDraft { d ->
                                    val (s, e) = sanitizeTrim(d.clipStart + delta, d.clipEnd)
                                    d.copy(clipStart = s, clipEnd = e)
                                }
                            },
                            onEndDrag = { delta ->
                                state.updateDraft { d ->
                                    val (s, e) = sanitizeTrim(d.clipStart, d.clipEnd + delta)
                                    d.copy(clipStart = s, clipEnd = e)
                                }
                            },
                            frames = filmstripFrames,
                        )
                    }
                }
            }

            // Extras toolbar
            Row(
                modifier = Modifier.padding(horizontal = 18.dp).padding(top = 12.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ToolChip(
                    icon = Icons.Rounded.TextFields,
                    label = stringResource(R.string.tool_text),
                    active = draft.textOverlay != null,
                    onClick = { showTextDialog = true },
                    modifier = Modifier.weight(1f),
                )
                ToolChip(
                    icon = Icons.Rounded.Brush,
                    label = stringResource(R.string.tool_draw),
                    active = draft.doodle,
                    onClick = { state.updateDraft { it.copy(doodle = !it.doodle) } },
                    modifier = Modifier.weight(1f),
                )
            }

            // WhatsApp limits for this sticker
            OndaCard(
                modifier = Modifier.padding(horizontal = 18.dp).padding(top = 12.dp).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Column {
                    Text(stringResource(R.string.size_card_sticker), style = OndaType.CardTitle)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(
                            if (animated) R.string.size_sub_animated else R.string.size_sub_static,
                        ),
                        style = OndaType.Small,
                    )
                }
            }
        }

        // Sticky bottom CTA
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0x00FFFDF9), OndaPaper, OndaPaper)))
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp, bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GradientButton(
                text = stringResource(R.string.editor_next),
                onClick = { state.goToSoundStep() },
            )
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.editor_next_caption), style = OndaType.Small)
        }
    }

    if (showTextDialog) {
        TextOverlayDialog(
            initial = draft.textOverlay,
            onDismiss = { showTextDialog = false },
            onSave = { value ->
                state.updateDraft { it.copy(textOverlay = value) }
                showTextDialog = false
            },
        )
    }
}

@Composable
private fun ToolChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(shape)
            .background(if (active) Color(0xFFFFEFE5) else Color.White)
            .border(1.dp, if (active) Color(0xFFFFB48F) else OndaLine, shape)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) OndaCoral else Color(0xFF3A3346),
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = TextStyle(
                fontFamily = InterFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = if (active) OndaCoral else Color(0xFF3A3346),
            ),
        )
    }
}

@Composable
private fun SoundEditorScreen(state: OndaState, packId: String, draft: StickerDraft) {
    val pack = state.pack(packId)
    val context = LocalContext.current
    val animated = draft.media.kind != MediaKind.PHOTO
    val soundOn = draft.soundEnabled
    var playing by remember { mutableStateOf(false) }

    val soundUri = when {
        draft.soundSource == SoundSource.VIDEO_TRACK && draft.media.kind == MediaKind.VIDEO -> draft.media.uri
        else -> draft.audioUri
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val label = MediaFiles.displayName(context, uri)
            state.updateDraft {
                it.copy(
                    soundSource = SoundSource.AUDIO_FILE,
                    audioUri = uri.toString(),
                    audioLabel = label,
                    soundEnabled = true,
                )
            }
        }
    }
    val pickAudio: () -> Unit = { audioPicker.launch(arrayOf("audio/*")) }

    val amplitudes by produceState<List<Float>>(
        initialValue = emptyList(),
        key1 = soundUri,
    ) {
        value = soundUri?.let { uri ->
            AudioWaveform.extract(
                context = context.applicationContext,
                uri = uri,
                maxSeconds = WaRules.MAX_CLIP_SECONDS,
                bucketCount = 64,
            )
        } ?: emptyList()
    }

    val previewPlayer = remember { AudioPreviewPlayer(context.applicationContext) }
    DisposableEffect(Unit) {
        onDispose { previewPlayer.stop() }
    }
    LaunchedEffect(soundUri) {
        previewPlayer.stop()
        playing = false
    }
    LaunchedEffect(playing) {
        if (playing) {
            val durationMs = ((draft.soundEnd - draft.soundStart) * 1000f).toLong().coerceAtLeast(100L)
            delay(durationMs)
            if (playing) {
                previewPlayer.stop()
                playing = false
            }
        }
    }

    Box(Modifier.fillMaxSize().ondaBackground().statusBarsPadding().navigationBarsPadding()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 144.dp),
        ) {
            OndaTopBar(
                title = stringResource(R.string.sound_title),
                onBack = { state.back() },
                trailing = { StepPill(stringResource(R.string.editor_step, 2, 2)) },
            )

            // Sticker context row
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .checkerboard(cell = 12.dp, shape = RoundedCornerShape(16.dp))
                        .border(1.dp, OndaLine, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    EditorFrame(
                        uri = draft.media.uri,
                        kind = draft.media.kind,
                        timeMs = (draft.clipStart * 1000f).toLong(),
                        sizePx = 160,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = pack?.name ?: "",
                        style = OndaType.CardTitle.copy(fontSize = 14.sp),
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = stringResource(
                            if (animated) R.string.sound_context_animated else R.string.sound_context_static,
                        ),
                        style = OndaType.Meta,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .shadow(8.dp, CircleShape, clip = false, ambientColor = OndaCoral, spotColor = OndaCoral)
                        .clip(CircleShape)
                        .background(BrandBrush)
                        .clickable {
                            if (playing) {
                                previewPlayer.stop()
                                playing = false
                            } else if (soundUri != null) {
                                playing = previewPlayer.play(
                                    soundUri,
                                    (draft.soundStart * 1000f).toLong().coerceAtLeast(0L),
                                )
                            } else {
                                pickAudio()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play_preview),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            // Sound source
            Box(Modifier.fillMaxWidth().padding(top = 14.dp), contentAlignment = Alignment.Center) {
                if (draft.media.kind == MediaKind.VIDEO) {
                    Segmented(
                        options = listOf(
                            stringResource(R.string.sound_source_video),
                            stringResource(R.string.sound_source_file),
                        ),
                        selectedIndex = if (draft.soundSource == SoundSource.VIDEO_TRACK) 0 else 1,
                        onSelect = { index ->
                            if (index == 0) {
                                state.updateDraft { it.copy(soundSource = SoundSource.VIDEO_TRACK) }
                            } else {
                                pickAudio()
                            }
                        },
                    )
                } else {
                    Segmented(
                        options = listOf(
                            stringResource(R.string.sound_source_file),
                            stringResource(R.string.sound_source_voice_soon),
                        ),
                        selectedIndex = if (draft.soundSource == SoundSource.AUDIO_FILE) 0 else 1,
                        onSelect = { index ->
                            if (index == 0) pickAudio() else state.notifyToast(OndaToast.VoiceSoon)
                        },
                    )
                }
            }

            // Waveform trimmer with real decoded amplitudes
            OndaCard(
                modifier = Modifier.padding(horizontal = 18.dp).padding(top = 12.dp).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Column(Modifier.alpha(if (soundOn) 1f else 0.5f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.sound_card_title), style = OndaType.CardTitle)
                        if (soundOn) {
                            PillTag(
                                text = stringResource(R.string.sound_tag, oneDecimal(draft.soundSeconds)),
                                background = OndaTealSoft,
                                foreground = OndaTealInk,
                            )
                        } else {
                            PillTag(
                                text = stringResource(R.string.sound_tag_off),
                                background = OndaDraftBg,
                                foreground = OndaDraftInk,
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(stringResource(R.string.sound_hint), style = OndaType.Small)
                    Spacer(Modifier.height(4.dp))
                    WaveformTrimmer(
                        start = draft.soundStart,
                        end = draft.soundEnd,
                        max = WaRules.MAX_CLIP_SECONDS,
                        onStartDrag = { delta ->
                            state.updateDraft { d ->
                                val (s, e) = sanitizeTrim(d.soundStart + delta, d.soundEnd)
                                d.copy(soundStart = s, soundEnd = e)
                            }
                        },
                        onEndDrag = { delta ->
                            state.updateDraft { d ->
                                val (s, e) = sanitizeTrim(d.soundStart, d.soundEnd + delta)
                                d.copy(soundStart = s, soundEnd = e)
                            }
                        },
                        enabled = soundOn,
                        amplitudes = amplitudes,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(5.dp).clip(CircleShape).background(OndaTeal))
                        Spacer(Modifier.width(6.dp))
                        val sourceLabel = when {
                            draft.soundSource == SoundSource.VIDEO_TRACK ->
                                stringResource(R.string.sound_from_video_track)
                            draft.audioLabel != null && draft.audioLabel.isNotBlank() -> draft.audioLabel
                            else -> stringResource(R.string.sound_file_caption)
                        }
                        Text(
                            text = sourceLabel,
                            style = OndaType.Small.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Optional sound toggle
            OndaCard(
                modifier = Modifier.padding(horizontal = 18.dp).padding(top = 12.dp).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(OndaTealSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VolumeUp,
                            contentDescription = null,
                            tint = OndaTealInk,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.sound_toggle_title),
                            style = OndaType.CardTitle.copy(fontSize = 13.5.sp),
                        )
                        Spacer(Modifier.height(1.dp))
                        Text(stringResource(R.string.sound_toggle_sub), style = OndaType.Small)
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = soundOn,
                        onCheckedChange = { on -> state.updateDraft { it.copy(soundEnabled = on) } },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = OndaTeal,
                            checkedBorderColor = OndaTeal,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = OndaDraftBg,
                            uncheckedBorderColor = OndaLine,
                        ),
                    )
                }
            }

            // Sound format (static WhatsApp limits, no mock numbers)
            OndaCard(
                modifier = Modifier.padding(horizontal = 18.dp).padding(top = 12.dp).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Column(Modifier.alpha(if (soundOn) 1f else 0.5f)) {
                    Text(stringResource(R.string.sound_size_title), style = OndaType.CardTitle)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip(stringResource(R.string.chip_opus))
                        Chip(stringResource(R.string.chip_mono))
                        Chip(stringResource(R.string.chip_max_kb))
                        Chip(stringResource(R.string.chip_max))
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.VolumeUp,
                    contentDescription = null,
                    tint = OndaMuted,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.sound_info), style = OndaType.Small)
            }
        }

        // Sticky bottom CTA
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0x00FFFDF9), OndaPaper, OndaPaper)))
                .padding(horizontal = 18.dp)
                .padding(top = 12.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (state.saving) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(
                        color = OndaCoral,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.sound_saving),
                        style = OndaType.CardTitle.copy(fontSize = 14.sp),
                    )
                }
                Spacer(Modifier.height(8.dp))
            } else {
                GradientButton(
                    text = stringResource(R.string.sound_save),
                    onClick = { state.saveDraft(withSound = true) },
                )
                Spacer(Modifier.height(4.dp))
                GhostButton(
                    text = stringResource(R.string.sound_skip),
                    onClick = { state.saveDraft(withSound = false) },
                )
            }
        }
    }
}
