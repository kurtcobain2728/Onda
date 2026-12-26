package com.onda.stickers.state

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.onda.stickers.data.db.OndaRepository
import com.onda.stickers.data.export.StickerExporter
import com.onda.stickers.domain.MediaItem
import com.onda.stickers.domain.OndaToast
import com.onda.stickers.domain.PackKind
import com.onda.stickers.domain.Sticker
import com.onda.stickers.domain.StickerDefaults
import com.onda.stickers.domain.StickerDraft
import com.onda.stickers.domain.StickerPack
import com.onda.stickers.domain.canAddSticker
import com.onda.stickers.domain.canAddToWhatsApp
import com.onda.stickers.domain.markedInWhatsApp
import com.onda.stickers.domain.newDraft
import com.onda.stickers.domain.packAccepts
import com.onda.stickers.domain.renamed
import com.onda.stickers.domain.replacePack
import com.onda.stickers.domain.withSticker
import com.onda.stickers.domain.withoutSticker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

sealed interface Screen {
    data object Home : Screen
    data class PackDetail(val packId: String) : Screen
    data class MediaPicker(val packId: String) : Screen
    data class Editor(val packId: String, val step: Int) : Screen
}

sealed interface OndaSheet {
    data object NewPack : OndaSheet
    data class RenamePack(val packId: String) : OndaSheet
    data class StickerViewer(val packId: String, val stickerId: String) : OndaSheet
    data class WhatsAppConfirm(val packId: String) : OndaSheet
    data object About : OndaSheet
}

data class ToastEvent(val id: Long, val toast: OndaToast)

/**
 * UI state for the whole app. Every action is applied in memory and mirrored
 * to Room + private files through [OndaRepository]; sticker export runs the
 * FFmpeg engine through [StickerExporter].
 */
@Stable
class OndaState(
    initialPacks: List<StickerPack> = emptyList(),
    private val exporter: StickerExporter? = null,
    private val repository: OndaRepository? = null,
    private val scope: CoroutineScope? = null,
) {

    var packs by mutableStateOf(initialPacks)
        private set

    /** True while the initial Room load is running. */
    var loading by mutableStateOf(repository != null)
        private set

    /** True while FFmpeg is exporting the current draft. */
    var saving by mutableStateOf(false)
        private set

    var screen by mutableStateOf<Screen>(Screen.Home)
        private set

    var sheet by mutableStateOf<OndaSheet?>(null)
        private set

    var draft by mutableStateOf<StickerDraft?>(null)
        private set

    var toast by mutableStateOf<ToastEvent?>(null)
        private set

    private var toastSequence = 0L
    private var lastPersist: Job? = null

    init {
        val repo = repository
        val coroutineScope = scope
        if (repo != null && coroutineScope != null) {
            coroutineScope.launch {
                val loaded = runCatching { repo.loadPacks() }.getOrDefault(emptyList())
                withContext(Dispatchers.Main.immediate) {
                    // Keep anything created in memory while the disk load was in flight.
                    packs = (loaded + packs).distinctBy { it.id }
                    loading = false
                }
            }
        }
    }

    private fun nextId(prefix: String) = "$prefix-${UUID.randomUUID()}"

    fun pack(id: String): StickerPack? = packs.firstOrNull { it.id == id }

    fun sticker(packId: String, stickerId: String): Sticker? =
        pack(packId)?.stickers?.firstOrNull { it.id == stickerId }

    private fun updatePack(packId: String, transform: (StickerPack) -> StickerPack) {
        val current = pack(packId) ?: return
        packs = packs.replacePack(transform(current))
    }

    private fun emit(event: OndaToast) {
        toast = ToastEvent(toastSequence++, event)
    }

    fun notifyToast(event: OndaToast) = emit(event)

    fun clearToast(id: Long) {
        if (toast?.id == id) toast = null
    }

    /** Serialized background write; later snapshots always land after earlier ones. */
    private fun persist(snapshot: StickerPack, regenerateTray: Boolean) {
        val repo = repository ?: return
        val coroutineScope = scope ?: return
        val previous = lastPersist
        lastPersist = coroutineScope.launch {
            previous?.join()
            val saved = runCatching { repo.savePack(snapshot, regenerateTray) }.getOrNull() ?: return@launch
            withContext(Dispatchers.Main.immediate) {
                val current = pack(saved.id) ?: return@withContext
                if (current.trayIconPath != saved.trayIconPath) {
                    packs = packs.replacePack(current.copy(trayIconPath = saved.trayIconPath))
                }
            }
        }
    }

    /** Suspends until every queued Room write finished (used before handing a pack to WhatsApp). */
    suspend fun awaitPersistence() {
        lastPersist?.join()
    }

    // ------------------------------------------------------------ navigation

    fun openPack(packId: String) {
        screen = Screen.PackDetail(packId)
    }

    fun openNewPack() {
        sheet = OndaSheet.NewPack
    }

    fun openRename(packId: String) {
        sheet = OndaSheet.RenamePack(packId)
    }

    fun openSticker(packId: String, stickerId: String) {
        sheet = OndaSheet.StickerViewer(packId, stickerId)
    }

    fun openAbout() {
        sheet = OndaSheet.About
    }

    fun openWhatsAppConfirm(packId: String) {
        val p = pack(packId) ?: return
        if (p.canAddToWhatsApp() && !p.inWhatsApp) sheet = OndaSheet.WhatsAppConfirm(packId)
    }

    fun dismissSheet() {
        sheet = null
    }

    /** Returns true when there was something to go back to. */
    fun back(): Boolean {
        if (saving) return true
        if (sheet != null) {
            sheet = null
            return true
        }
        when (val current = screen) {
            Screen.Home -> return false
            is Screen.Editor -> {
                if (current.step == 2) {
                    screen = Screen.Editor(current.packId, 1)
                } else {
                    draft = null
                    screen = Screen.MediaPicker(current.packId)
                }
            }
            is Screen.MediaPicker -> screen = Screen.PackDetail(current.packId)
            is Screen.PackDetail -> screen = Screen.Home
        }
        return true
    }

    // ------------------------------------------------------------ pack actions

    fun createPack(name: String, kind: PackKind) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val created = StickerPack(id = nextId("pack"), name = clean, kind = kind)
        packs = packs + created
        sheet = null
        screen = Screen.PackDetail(created.id)
        emit(OndaToast.PackCreated(clean))
        persist(created, regenerateTray = true)
    }

    fun renamePack(packId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        val current = pack(packId) ?: return
        val changed = current.renamed(clean)
        if (changed != current) {
            packs = packs.replacePack(changed)
            persist(changed, regenerateTray = false)
            emit(OndaToast.Renamed)
        }
        sheet = null
    }

    fun deleteSticker(packId: String, stickerId: String) {
        val current = pack(packId) ?: return
        val updated = current.withoutSticker(stickerId)
        if (updated != current) {
            packs = packs.replacePack(updated)
            persist(updated, regenerateTray = true)
            emit(OndaToast.StickerDeleted)
        }
        sheet = null
    }

    /** Marks the pack as added after WhatsApp returned RESULT_OK. */
    fun confirmAddToWhatsApp(packId: String) {
        val p = pack(packId) ?: return
        if (!p.canAddToWhatsApp()) return
        val updated = p.markedInWhatsApp()
        if (updated != p) {
            packs = packs.replacePack(updated)
            persist(updated, regenerateTray = false)
        }
        sheet = null
        emit(OndaToast.AddedToWhatsApp(p.name))
    }

    // ------------------------------------------------------------ sticker flow

    fun startAddingSticker(packId: String) {
        val p = pack(packId) ?: return
        if (!p.canAddSticker()) {
            emit(OndaToast.LimitReached)
            return
        }
        screen = Screen.MediaPicker(packId)
    }

    fun pickMedia(packId: String, media: MediaItem) {
        val p = pack(packId) ?: return
        if (!p.canAddSticker()) {
            emit(OndaToast.LimitReached)
            return
        }
        if (!p.kind.packAccepts(media.kind)) return
        draft = newDraft(packId, media)
        screen = Screen.Editor(packId, 1)
    }

    fun updateDraft(transform: (StickerDraft) -> StickerDraft) {
        draft = draft?.let(transform)
    }

    fun goToSoundStep() {
        val d = draft ?: return
        screen = Screen.Editor(d.packId, 2)
    }

    fun saveDraft(withSound: Boolean) {
        if (saving) return
        val d = draft ?: return
        val p = pack(d.packId) ?: return
        if (!p.canAddSticker()) {
            emit(OndaToast.LimitReached)
            return
        }
        val hasSound = withSound && d.soundEnabled
        val stickerId = nextId("st")
        val export = exporter
        val coroutineScope = scope
        if (export == null || coroutineScope == null) {
            val sticker = buildSticker(
                stickerId = stickerId,
                draft = d,
                pack = p,
                hasSound = hasSound,
                soundSeconds = if (hasSound) d.soundSeconds else null,
                artPath = null,
                soundPath = null,
            )
            val updated = p.withSticker(sticker)
            packs = packs.replacePack(updated)
            persist(updated, regenerateTray = true)
            draft = null
            screen = Screen.PackDetail(p.id)
            emit(OndaToast.StickerAdded(p.name, hasSound))
            return
        }
        saving = true
        coroutineScope.launch {
            val result = runCatching {
                export.export(d.copy(soundEnabled = hasSound), stickerId)
            }
            withContext(Dispatchers.Main.immediate) {
                saving = false
                result.onSuccess { exported ->
                    val currentPack = pack(d.packId)
                    if (currentPack != null && currentPack.canAddSticker()) {
                        val sticker = buildSticker(
                            stickerId = stickerId,
                            draft = d,
                            pack = currentPack,
                            hasSound = exported.hasSound,
                            soundSeconds = exported.soundSeconds,
                            artPath = exported.artPath,
                            soundPath = exported.soundPath,
                        )
                        val updatedPack = currentPack.withSticker(sticker)
                        packs = packs.replacePack(updatedPack)
                        persist(updatedPack, regenerateTray = true)
                        if (draft == d) draft = null
                        if (screen == Screen.Editor(d.packId, 2) || screen == Screen.Editor(d.packId, 1)) {
                            screen = Screen.PackDetail(d.packId)
                        }
                        emit(OndaToast.StickerAdded(currentPack.name, exported.hasSound))
                    } else {
                        emit(OndaToast.LimitReached)
                    }
                }.onFailure {
                    emit(OndaToast.ExportFailed)
                }
            }
        }
    }

    private fun buildSticker(
        stickerId: String,
        draft: StickerDraft,
        pack: StickerPack,
        hasSound: Boolean,
        soundSeconds: Float?,
        artPath: String?,
        soundPath: String?,
    ): Sticker = Sticker(
        id = stickerId,
        hasSound = hasSound,
        soundSeconds = soundSeconds,
        textOverlay = draft.textOverlay,
        doodle = draft.doodle,
        frameMode = draft.frameMode,
        artPath = artPath,
        soundPath = soundPath,
        emojis = StickerDefaults.emojisFor(draft.media.kind),
        accessibilityText = StickerDefaults.accessibilityText(pack.kind, draft),
    )
}
