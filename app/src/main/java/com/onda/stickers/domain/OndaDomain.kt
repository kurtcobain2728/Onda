package com.onda.stickers.domain

import java.util.Locale
import kotlin.math.roundToInt

/** WhatsApp's published sticker rules, mirrored on-device (see README). */
object WaRules {
    const val MIN_STICKERS = 3
    const val MAX_STICKERS = 30
    const val STATIC_MAX_KB = 100
    const val ANIMATED_MAX_KB = 500
    const val SOUND_MAX_KB = 256
    const val MAX_CLIP_SECONDS = 10f
    const val MIN_TRIM_SPAN = 0.5f
    const val MAX_TEXT_LENGTH = 24
    const val STICKER_PX = 512
}

enum class PackKind { STATIC, ANIMATED }

enum class MediaKind { PHOTO, VIDEO, GIF }

enum class FrameMode { FIT, FILL, CUTOUT }

enum class SoundSource {
    VIDEO_TRACK,
    AUDIO_FILE;

    companion object {
        fun defaultFor(kind: MediaKind): SoundSource =
            if (kind == MediaKind.VIDEO) VIDEO_TRACK else AUDIO_FILE
    }
}

data class Sticker(
    val id: String,
    val hasSound: Boolean = false,
    val soundSeconds: Float? = null,
    val textOverlay: String? = null,
    val doodle: Boolean = false,
    val frameMode: FrameMode = FrameMode.FIT,
    /** App-private path of the encoded WebP artwork (set once the export engine runs). */
    val artPath: String? = null,
    /** App-private path of the encoded sound file (.opus / .m4a), when [hasSound]. */
    val soundPath: String? = null,
)

data class StickerPack(
    val id: String,
    val name: String,
    val kind: PackKind,
    val stickers: List<Sticker> = emptyList(),
    val inWhatsApp: Boolean = false,
)

/** Metadata handed over by the gallery/backend; artwork and encoded files come later. */
data class MediaItem(
    val id: String,
    val kind: MediaKind,
    val label: String,
    /** Content URI of the original media on the device, when it comes from MediaStore. */
    val uri: String? = null,
    val durationMs: Long? = null,
    val mimeType: String? = null,
    val dateAddedSeconds: Long? = null,
    val sizeBytes: Long? = null,
)

data class StickerDraft(
    val packId: String,
    val media: MediaItem,
    val frameMode: FrameMode = FrameMode.FIT,
    val clipStart: Float = 0f,
    val clipEnd: Float = WaRules.MAX_CLIP_SECONDS,
    val textOverlay: String? = null,
    val doodle: Boolean = false,
    val soundEnabled: Boolean = true,
    val soundSource: SoundSource = SoundSource.AUDIO_FILE,
    val soundStart: Float = 0f,
    val soundEnd: Float = WaRules.MAX_CLIP_SECONDS,
    /** Content URI of the audio file picked from the phone (when using AUDIO_FILE). */
    val audioUri: String? = null,
    val audioLabel: String? = null,
) {
    val clipSeconds: Float get() = clipEnd - clipStart
    val soundSeconds: Float get() = soundEnd - soundStart
}

sealed interface OndaToast {
    data class PackCreated(val name: String) : OndaToast
    data class StickerAdded(val packName: String, val withSound: Boolean) : OndaToast
    data object StickerDeleted : OndaToast
    data class AddedToWhatsApp(val packName: String) : OndaToast
    data object Renamed : OndaToast
    data object LimitReached : OndaToast
    data object VoiceSoon : OndaToast
    data object ExportFailed : OndaToast
}

// ---------------------------------------------------------------- pack rules

fun StickerPack.canAddToWhatsApp(): Boolean =
    stickers.size in WaRules.MIN_STICKERS..WaRules.MAX_STICKERS

fun StickerPack.canAddSticker(): Boolean = stickers.size < WaRules.MAX_STICKERS

fun StickerPack.soundCount(): Int = stickers.count { it.hasSound }

fun StickerPack.sizeLimitKb(): Int =
    if (kind == PackKind.ANIMATED) WaRules.ANIMATED_MAX_KB else WaRules.STATIC_MAX_KB

fun PackKind.packAccepts(media: MediaKind): Boolean = when (this) {
    PackKind.STATIC -> media == MediaKind.PHOTO
    PackKind.ANIMATED -> media != MediaKind.PHOTO
}

fun StickerPack.withSticker(sticker: Sticker): StickerPack =
    if (!canAddSticker()) this else copy(stickers = stickers + sticker, inWhatsApp = false)

fun StickerPack.withoutSticker(stickerId: String): StickerPack =
    copy(stickers = stickers.filterNot { it.id == stickerId }, inWhatsApp = false)

fun StickerPack.renamed(newName: String): StickerPack {
    val clean = newName.trim()
    return if (clean.isEmpty() || clean == name) this else copy(name = clean, inWhatsApp = false)
}

fun StickerPack.markedInWhatsApp(): StickerPack =
    if (canAddToWhatsApp()) copy(inWhatsApp = true) else this

fun List<StickerPack>.replacePack(updated: StickerPack): List<StickerPack> =
    map { if (it.id == updated.id) updated else it }

// ---------------------------------------------------------------- trim + formatting

/**
 * Clamps a clip/sound selection into `0..max` keeping at least [minSpan] between
 * both handles, so a drag on either handle can never cross the other.
 */
fun sanitizeTrim(
    startRaw: Float,
    endRaw: Float,
    max: Float = WaRules.MAX_CLIP_SECONDS,
    minSpan: Float = WaRules.MIN_TRIM_SPAN,
): Pair<Float, Float> {
    val start = startRaw.coerceIn(0f, max - minSpan)
    val end = endRaw.coerceIn(start + minSpan, max)
    return start to end
}

/** 6.1f -> "0:06.1" */
fun formatSeconds(seconds: Float): String {
    val clamped = seconds.coerceAtLeast(0f)
    val tenths = (clamped * 10f).roundToInt()
    val minutes = tenths / 600
    val secs = (tenths % 600) / 10
    val tenth = tenths % 10
    return String.format(Locale.US, "%d:%02d.%d", minutes, secs, tenth)
}

/** 6.1f -> "6.1" */
fun oneDecimal(seconds: Float): String = String.format(Locale.US, "%.1f", seconds)

fun newDraft(packId: String, media: MediaItem): StickerDraft = StickerDraft(
    packId = packId,
    media = media,
    soundSource = SoundSource.defaultFor(media.kind),
)
