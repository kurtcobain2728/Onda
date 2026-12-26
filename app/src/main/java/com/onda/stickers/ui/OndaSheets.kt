package com.onda.stickers.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.onda.stickers.R
import com.onda.stickers.data.whatsapp.AddPlan
import com.onda.stickers.data.whatsapp.WhatsAppBridge
import com.onda.stickers.domain.OndaToast
import com.onda.stickers.domain.PackKind
import com.onda.stickers.domain.Sticker
import com.onda.stickers.domain.StickerPack
import com.onda.stickers.domain.WaRules
import com.onda.stickers.domain.artworkPath
import com.onda.stickers.domain.oneDecimal
import com.onda.stickers.domain.soundCount
import com.onda.stickers.state.OndaSheet
import com.onda.stickers.state.OndaState
import com.onda.stickers.ui.components.BrandGlyph
import com.onda.stickers.ui.components.GhostButton
import com.onda.stickers.ui.components.GradientButton
import com.onda.stickers.ui.components.InfoNote
import com.onda.stickers.ui.components.PackPlaceholder
import com.onda.stickers.ui.components.OndaCard
import com.onda.stickers.ui.components.OndaTextField
import com.onda.stickers.ui.components.PillTag
import com.onda.stickers.ui.components.Segmented
import com.onda.stickers.ui.components.SoftButton
import com.onda.stickers.ui.components.StickerTile
import com.onda.stickers.ui.components.Wordmark
import com.onda.stickers.ui.theme.OndaInk
import com.onda.stickers.ui.theme.OndaMuted
import com.onda.stickers.ui.theme.OndaPaper
import com.onda.stickers.ui.theme.OndaTealInk
import com.onda.stickers.ui.theme.OndaTealSoft
import com.onda.stickers.ui.theme.OndaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SheetBackdrop(
    onDismiss: () -> Unit,
    bottom: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x7317131F))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = if (bottom) Alignment.BottomCenter else Alignment.Center,
        ) {
            val shape = if (bottom) {
                RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            } else {
                RoundedCornerShape(26.dp)
            }
            val cardModifier = if (bottom) {
                Modifier.fillMaxWidth()
            } else {
                Modifier.padding(horizontal = 22.dp).fillMaxWidth()
            }
            Column(
                modifier = cardModifier
                    .clip(shape)
                    .background(OndaPaper)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .then(if (bottom) Modifier.navigationBarsPadding() else Modifier)
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                content = content,
            )
        }
    }
}

@Composable
fun OndaSheetHost(state: OndaState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bridge = remember(context.applicationContext) { WhatsAppBridge(context.applicationContext) }
    var pendingPackId by rememberSaveable { mutableStateOf<String?>(null) }
    val addPackLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val packId = pendingPackId
        pendingPackId = null
        if (packId != null) {
            if (result.resultCode == Activity.RESULT_OK) {
                state.confirmAddToWhatsApp(packId)
            } else {
                val validationError = result.data?.getStringExtra(WhatsAppBridge.EXTRA_VALIDATION_ERROR)
                if (!validationError.isNullOrBlank()) {
                    Log.e("OndaWhatsApp", "WhatsApp rejected pack $packId: $validationError")
                }
                state.dismissSheet()
                state.notifyToast(OndaToast.WhatsAppFailed)
            }
        }
    }

    when (val sheet = state.sheet) {
        null -> Unit
        OndaSheet.NewPack -> NewPackSheet(
            onDismiss = state::dismissSheet,
            onCreate = { name, kind -> state.createPack(name, kind) },
        )
        is OndaSheet.RenamePack -> {
            val pack = state.pack(sheet.packId)
            if (pack != null) {
                RenamePackSheet(
                    pack = pack,
                    onDismiss = state::dismissSheet,
                    onRename = { state.renamePack(pack.id, it) },
                )
            }
        }
        is OndaSheet.StickerViewer -> {
            val pack = state.pack(sheet.packId)
            val sticker = state.sticker(sheet.packId, sheet.stickerId)
            if (pack != null && sticker != null) {
                StickerViewerSheet(
                    pack = pack,
                    sticker = sticker,
                    onDismiss = state::dismissSheet,
                    onDelete = { state.deleteSticker(pack.id, sticker.id) },
                )
            }
        }
        is OndaSheet.WhatsAppConfirm -> {
            val pack = state.pack(sheet.packId)
            if (pack != null) {
                WhatsAppConfirmSheet(
                    pack = pack,
                    onDismiss = state::dismissSheet,
                    onConfirm = {
                        scope.launch {
                            state.awaitPersistence()
                            val current = state.pack(pack.id) ?: return@launch
                            val plan = withContext(Dispatchers.IO) { bridge.plan(current) }
                            when (plan) {
                                is AddPlan.Launch -> {
                                    pendingPackId = current.id
                                    state.dismissSheet()
                                    try {
                                        addPackLauncher.launch(plan.intent)
                                    } catch (_: ActivityNotFoundException) {
                                        pendingPackId = null
                                        state.notifyToast(OndaToast.WhatsAppMissing)
                                    }
                                }

                                AddPlan.AlreadyAdded -> state.confirmAddToWhatsApp(current.id)
                                AddPlan.MissingWhatsApp -> {
                                    state.dismissSheet()
                                    state.notifyToast(OndaToast.WhatsAppMissing)
                                }

                                AddPlan.UpdateWhatsAppRequired -> {
                                    state.dismissSheet()
                                    state.notifyToast(OndaToast.WhatsAppUpdateRequired)
                                }
                            }
                        }
                    },
                )
            }
        }
        OndaSheet.About -> AboutSheet(onDismiss = state::dismissSheet)
    }
}

@Composable
private fun NewPackSheet(
    onDismiss: () -> Unit,
    onCreate: (String, PackKind) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(PackKind.ANIMATED) }

    SheetBackdrop(onDismiss = onDismiss, bottom = true) {
        Text(stringResource(R.string.new_pack_title), style = OndaType.DialogTitle)
        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.new_pack_name_label),
            style = OndaType.Small.copy(color = OndaInk, fontWeight = FontWeight.Bold),
        )
        Spacer(Modifier.height(8.dp))
        OndaTextField(
            value = name,
            onValueChange = { name = it },
            placeholder = stringResource(R.string.new_pack_name_placeholder),
            maxLength = 32,
        )
        Spacer(Modifier.height(14.dp))
        Segmented(
            options = listOf(stringResource(R.string.pack_kind_static), stringResource(R.string.pack_kind_animated)),
            selectedIndex = if (kind == PackKind.STATIC) 0 else 1,
            onSelect = { kind = if (it == 0) PackKind.STATIC else PackKind.ANIMATED },
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(
                if (kind == PackKind.STATIC) R.string.new_pack_kind_static_desc else R.string.new_pack_kind_animated_desc,
            ),
            style = OndaType.Small,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Spacer(Modifier.height(18.dp))
        GradientButton(
            text = stringResource(R.string.new_pack_create),
            onClick = { onCreate(name, kind) },
            enabled = name.isNotBlank(),
            height = 50.dp,
        )
    }
}

@Composable
private fun RenamePackSheet(
    pack: StickerPack,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
) {
    var name by remember(pack.id) { mutableStateOf(pack.name) }

    SheetBackdrop(onDismiss = onDismiss, bottom = false) {
        Text(stringResource(R.string.rename_title), style = OndaType.DialogTitle)
        Spacer(Modifier.height(14.dp))
        OndaTextField(
            value = name,
            onValueChange = { name = it },
            placeholder = stringResource(R.string.new_pack_name_placeholder),
            maxLength = 32,
        )
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) {
                SoftButton(
                    text = stringResource(R.string.action_cancel),
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Box(Modifier.weight(1f)) {
                GradientButton(
                    text = stringResource(R.string.action_save),
                    onClick = { onRename(name) },
                    enabled = name.isNotBlank(),
                    height = 46.dp,
                )
            }
        }
    }
}

@Composable
private fun StickerViewerSheet(
    pack: StickerPack,
    sticker: Sticker,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
) {
    SheetBackdrop(onDismiss = onDismiss, bottom = false) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            StickerTile(
                hasSound = sticker.hasSound,
                artPath = sticker.artPath,
                modifier = Modifier.size(176.dp),
                badgeSize = 28.dp,
            )
            Spacer(Modifier.height(12.dp))
            Text(pack.name, style = OndaType.Meta)
            Spacer(Modifier.height(4.dp))
            val info = if (sticker.hasSound && sticker.soundSeconds != null) {
                stringResource(R.string.viewer_sound, oneDecimal(sticker.soundSeconds))
            } else {
                stringResource(R.string.viewer_no_sound)
            }
            Text(
                text = info,
                style = OndaType.CardTitle.copy(color = if (sticker.hasSound) OndaTealInk else OndaMuted),
            )
            sticker.textOverlay?.let { overlay ->
                Spacer(Modifier.height(6.dp))
                Text("«$overlay»", style = OndaType.Small)
            }
            Spacer(Modifier.height(14.dp))
            GhostButton(
                text = stringResource(R.string.viewer_delete),
                onClick = onDelete,
                color = Color(0xFFC0392B),
            )
            Spacer(Modifier.height(4.dp))
            GradientButton(
                text = stringResource(R.string.action_close),
                onClick = onDismiss,
                height = 46.dp,
            )
        }
    }
}

@Composable
private fun WhatsAppConfirmSheet(
    pack: StickerPack,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    SheetBackdrop(onDismiss = onDismiss, bottom = false) {
        Text(
            text = stringResource(R.string.wa_dialog_title),
            style = OndaType.DialogTitle,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Spacer(Modifier.height(14.dp))
        OndaCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PackPlaceholder(
                    modifier = Modifier.size(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    artPath = pack.artworkPath(),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(pack.name, style = OndaType.PackName, maxLines = 1)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.wa_dialog_meta, pack.stickers.size, pack.soundCount()),
                        style = OndaType.Meta,
                    )
                }
                Spacer(Modifier.width(8.dp))
                PillTag(
                    text = stringResource(R.string.pack_status_in_whatsapp),
                    background = OndaTealSoft,
                    foreground = OndaTealInk,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.wa_dialog_body), style = OndaType.Body.copy(color = OndaMuted))
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) {
                SoftButton(
                    text = stringResource(R.string.action_cancel),
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Box(Modifier.weight(1f)) {
                GradientButton(
                    text = stringResource(R.string.wa_dialog_confirm),
                    onClick = onConfirm,
                    height = 46.dp,
                )
            }
        }
    }
}

@Composable
private fun AboutSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val version = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "0.1.0-dev"
    }

    SheetBackdrop(onDismiss = onDismiss, bottom = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrandGlyph(size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                Wordmark(fontSize = 28.sp)
                Text(
                    text = stringResource(R.string.about_version, version),
                    style = OndaType.Small,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.about_body), style = OndaType.Body.copy(color = OndaInk))
        Spacer(Modifier.height(10.dp))
        Text(stringResource(R.string.about_language), style = OndaType.Small)
        Spacer(Modifier.height(12.dp))
        InfoNote(stringResource(R.string.about_disclaimer))
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.about_team), style = OndaType.Small.copy(color = OndaInk))
        Spacer(Modifier.height(16.dp))
        GradientButton(
            text = stringResource(R.string.action_close),
            onClick = onDismiss,
            height = 48.dp,
        )
    }
}

@Composable
fun TextOverlayDialog(
    initial: String?,
    onDismiss: () -> Unit,
    onSave: (String?) -> Unit,
) {
    var value by remember(initial) { mutableStateOf(initial.orEmpty()) }

    SheetBackdrop(onDismiss = onDismiss, bottom = false) {
        Text(stringResource(R.string.text_dialog_title), style = OndaType.DialogTitle)
        Spacer(Modifier.height(12.dp))
        OndaTextField(
            value = value,
            onValueChange = { value = it },
            placeholder = stringResource(R.string.text_dialog_hint),
            maxLength = WaRules.MAX_TEXT_LENGTH,
        )
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.text_dialog_hint), style = OndaType.Small)
        Spacer(Modifier.height(12.dp))
        if (initial != null) {
            GhostButton(
                text = stringResource(R.string.text_dialog_remove),
                onClick = { onSave(null) },
            )
            Spacer(Modifier.height(2.dp))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) {
                SoftButton(
                    text = stringResource(R.string.action_cancel),
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Box(Modifier.weight(1f)) {
                GradientButton(
                    text = stringResource(R.string.action_save),
                    onClick = { onSave(value.trim().ifEmpty { null }) },
                    height = 46.dp,
                )
            }
        }
    }
}
