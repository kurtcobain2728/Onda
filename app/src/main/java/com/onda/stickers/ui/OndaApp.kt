package com.onda.stickers.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onda.stickers.OndaApplication
import com.onda.stickers.R
import com.onda.stickers.domain.OndaToast
import com.onda.stickers.state.OndaState
import com.onda.stickers.state.Screen
import com.onda.stickers.ui.screens.EditorScreen
import com.onda.stickers.ui.screens.HomeScreen
import com.onda.stickers.ui.screens.MediaPickerScreen
import com.onda.stickers.ui.screens.PackDetailScreen
import com.onda.stickers.ui.theme.InterFamily
import com.onda.stickers.ui.theme.OndaPaper
import kotlinx.coroutines.delay

@Composable
fun OndaApp() {
    val context = LocalContext.current
    val state = remember {
        val app = context.applicationContext as? OndaApplication
        OndaState(
            exporter = app?.container?.stickerExporter,
            repository = app?.container?.repository,
            scope = app?.container?.appScope,
        )
    }
    BackHandler(enabled = state.screen != Screen.Home || state.sheet != null) {
        state.back()
    }

    Box(Modifier.fillMaxSize().background(OndaPaper)) {
        when (val screen = state.screen) {
            Screen.Home -> HomeScreen(state)
            is Screen.PackDetail -> PackDetailScreen(state, screen.packId)
            is Screen.MediaPicker -> MediaPickerScreen(state, screen.packId)
            is Screen.Editor -> EditorScreen(state, screen.packId, screen.step)
        }

        OndaSheetHost(state)

        state.toast?.let { event ->
            val message = toastMessage(event.toast)
            LaunchedEffect(event.id) {
                delay(2200)
                state.clearToast(event.id)
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 26.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = message,
                    textAlign = TextAlign.Center,
                    style = TextStyle(
                        fontFamily = InterFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        color = Color.White,
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xE617131F))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun toastMessage(toast: OndaToast): String = when (toast) {
    is OndaToast.PackCreated -> stringResource(R.string.toast_pack_created, toast.name)
    is OndaToast.StickerAdded -> stringResource(
        if (toast.withSound) R.string.toast_sticker_added else R.string.toast_sticker_added_silent,
        toast.packName,
    )
    OndaToast.StickerDeleted -> stringResource(R.string.toast_sticker_deleted)
    is OndaToast.AddedToWhatsApp -> stringResource(R.string.toast_added_whatsapp, toast.packName)
    OndaToast.Renamed -> stringResource(R.string.toast_renamed)
    OndaToast.LimitReached -> stringResource(R.string.detail_limit_reached)
    OndaToast.VoiceSoon -> stringResource(R.string.toast_voice_soon)
    OndaToast.ExportFailed -> stringResource(R.string.toast_export_failed)
    OndaToast.WhatsAppMissing -> stringResource(R.string.toast_whatsapp_missing)
    OndaToast.WhatsAppUpdateRequired -> stringResource(R.string.toast_whatsapp_update_required)
    OndaToast.WhatsAppFailed -> stringResource(R.string.toast_whatsapp_failed)
}
