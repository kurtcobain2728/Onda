package com.onda.stickers.data.db

import android.content.Context
import androidx.room.withTransaction
import com.onda.stickers.domain.FrameMode
import com.onda.stickers.domain.PackKind
import com.onda.stickers.domain.Sticker
import com.onda.stickers.domain.StickerPack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Room + app-private files persistence for packs and stickers.
 * Files live in filesDir/stickers/<packId>/ next to the SQLite database rows.
 */
class OndaRepository(
    context: Context,
    private val database: OndaDatabase,
) {
    private val appContext = context.applicationContext
    private val dao = database.dao()
    private val stickersRoot = File(appContext.filesDir, "stickers")
    private val writeMutex = Mutex()

    suspend fun loadPacks(): List<StickerPack> = withContext(Dispatchers.IO) { loadPacksBlocking() }

    /** Blocking variant for ContentProvider Binder threads. */
    fun loadPacksBlocking(): List<StickerPack> {
        val packs = dao.getPacksBlocking()
        val stickersByPack = dao.getStickersBlocking().groupBy { it.packId }
        return packs.map { entity -> entity.toDomain(stickersByPack[entity.id].orEmpty()) }
    }

    fun packDir(packId: String): File = File(stickersRoot, packId)

    suspend fun savePack(pack: StickerPack, regenerateTray: Boolean): StickerPack =
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                val createdAt = dao.createdAt(pack.id) ?: System.currentTimeMillis()
                val packDir = File(stickersRoot, pack.id)
                if (!packDir.exists()) packDir.mkdirs()

                var trayPath = pack.trayIconPath
                if (regenerateTray || trayPath == null || !File(trayPath).isFile) {
                    val cover = pack.stickers
                        .firstOrNull { !it.artPath.isNullOrBlank() && File(it.artPath).isFile }
                        ?.artPath
                    val generated = TrayIconFactory.generate(packDir, cover)
                    if (generated != null) trayPath = generated.absolutePath
                }
                val updated = pack.copy(trayIconPath = trayPath)

                database.withTransaction {
                    dao.upsertPack(
                        PackEntity(
                            id = updated.id,
                            name = updated.name,
                            kind = updated.kind.name,
                            inWhatsApp = updated.inWhatsApp,
                            imageDataVersion = updated.imageDataVersion,
                            trayIconPath = updated.trayIconPath,
                            createdAt = createdAt,
                        ),
                    )
                    dao.deleteStickersFor(updated.id)
                    if (updated.stickers.isNotEmpty()) {
                        dao.upsertStickers(
                            updated.stickers.mapIndexed { index, sticker ->
                                sticker.toEntity(updated.id, index)
                            },
                        )
                    }
                }
                pruneUnusedFiles(packDir, updated)
                updated
            }
        }

    suspend fun deletePack(packId: String) {
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                dao.deletePack(packId)
                File(stickersRoot, packId).deleteRecursively()
            }
        }
    }

    private fun pruneUnusedFiles(packDir: File, pack: StickerPack) {
        if (!packDir.isDirectory) return
        val keep = buildSet {
            add(TrayIconFactory.TRAY_ICON_FILE)
            pack.stickers.forEach { sticker ->
                sticker.artPath?.let { add(File(it).name) }
                sticker.soundPath?.let { add(File(it).name) }
            }
        }
        packDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name !in keep && isGeneratedFile(file.name)) {
                file.delete()
            }
        }
    }

    private fun isGeneratedFile(name: String): Boolean =
        name.endsWith(".webp") || name.endsWith(".opus") || name.endsWith(".m4a") ||
            name.endsWith(".png") || name.endsWith(".tmp")

    private fun PackEntity.toDomain(stickerRows: List<StickerEntity>): StickerPack = StickerPack(
        id = id,
        name = name,
        kind = runCatching { PackKind.valueOf(kind) }.getOrDefault(PackKind.STATIC),
        stickers = stickerRows.sortedBy { it.position }.map { it.toDomain() },
        inWhatsApp = inWhatsApp,
        trayIconPath = trayIconPath,
        imageDataVersion = imageDataVersion,
    )

    private fun StickerEntity.toDomain(): Sticker = Sticker(
        id = id,
        hasSound = hasSound,
        soundSeconds = soundSeconds,
        textOverlay = textOverlay,
        doodle = doodle,
        frameMode = runCatching { FrameMode.valueOf(frameMode) }.getOrDefault(FrameMode.FIT),
        artPath = artPath,
        soundPath = soundPath,
        emojis = emojis.split(EMOJI_SEPARATOR).filter { it.isNotEmpty() },
        accessibilityText = accessibilityText,
    )

    private fun Sticker.toEntity(packId: String, position: Int): StickerEntity = StickerEntity(
        id = id,
        packId = packId,
        position = position,
        hasSound = hasSound,
        soundSeconds = soundSeconds,
        textOverlay = textOverlay,
        doodle = doodle,
        frameMode = frameMode.name,
        artPath = artPath,
        soundPath = soundPath,
        emojis = emojis.joinToString(EMOJI_SEPARATOR),
        accessibilityText = accessibilityText,
    )

    companion object {
        private const val EMOJI_SEPARATOR = "\u001F"
    }
}
