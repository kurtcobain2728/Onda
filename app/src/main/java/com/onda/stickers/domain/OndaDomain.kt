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
    val emoji: String,
    val gradient: Int,
    val hasSound: Boolean = false,
    val soundSeconds: Float? = null,
    val textOverlay: String? = null,
    val doodle: Boolean = false,
    val frameMode: FrameMode = FrameMode.FIT,
)

data class StickerPack(
    val id: String,
    val name: String,
    val kind: PackKind,
    val stickers: List<Sticker> = emptyList(),
    val inWhatsApp: Boolean = false,
)

/** Frontend placeholder for a gallery item; the real backend replaces this with decoded media. */
data class MediaSample(
    val id: String,
    val kind: MediaKind,
    val emoji: String,
    val gradient: Int,
    val label: String,
    val stickerKb: Int,
    val seconds: Float = 0f,
    val soundKb: Int = 84,
)

data class StickerDraft(
    val packId: String,
    val media: MediaSample,
    val frameMode: FrameMode = FrameMode.FIT,
    val clipStart: Float = 0f,
    val clipEnd: Float = 4.7f,
    val textOverlay: String? = null,
    val doodle: Boolean = false,
    val soundEnabled: Boolean = true,
    val soundSource: SoundSource = SoundSource.AUDIO_FILE,
    val soundStart: Float = DEFAULT_SOUND_START,
    val soundEnd: Float = DEFAULT_SOUND_END,
    val soundKb: Int = 84,
) {
    val clipSeconds: Float get() = clipEnd - clipStart
    val soundSeconds: Float get() = soundEnd - soundStart

    companion object {
        const val DEFAULT_SOUND_START = 0.8f
        const val DEFAULT_SOUND_END = 6.9f
    }
}

sealed interface OndaToast {
    data class PackCreated(val name: String) : OndaToast
    data class StickerAdded(val packName: String, val withSound: Boolean) : OndaToast
    data object StickerDeleted : OndaToast
    data class AddedToWhatsApp(val packName: String) : OndaToast
    data object Renamed : OndaToast
    data object LimitReached : OndaToast
    data object VoiceSoon : OndaToast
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

fun kbFraction(kb: Int, maxKb: Int): Float {
    if (maxKb <= 0) return 0f
    return (kb.toFloat() / maxKb.toFloat()).coerceIn(0f, 1f)
}

fun newDraft(packId: String, media: MediaSample): StickerDraft {
    val clipEnd = if (media.seconds > 0f) {
        minOf(media.seconds, 4.7f)
    } else {
        4.7f
    }.coerceAtLeast(WaRules.MIN_TRIM_SPAN)
    return StickerDraft(
        packId = packId,
        media = media,
        clipStart = 0f,
        clipEnd = clipEnd,
        soundSource = SoundSource.defaultFor(media.kind),
        soundKb = media.soundKb,
    )
}

// ---------------------------------------------------------------- mock catalog (static data until backend lands)

private fun stickersWithSounds(
    emojis: List<String>,
    gradient: Int,
    sounds: Map<Int, Float>,
): List<Sticker> = emojis.mapIndexed { index, emoji ->
    val sound = sounds[index]
    Sticker(
        id = "st-$gradient-$index",
        emoji = emoji,
        gradient = gradient,
        hasSound = sound != null,
        soundSeconds = sound,
    )
}

fun seedPacks(): List<StickerPack> = listOf(
    StickerPack(
        id = "pack-reactions",
        name = "Reacciones",
        kind = PackKind.ANIMATED,
        stickers = stickersWithSounds(
            emojis = listOf("😹", "😂", "🥳", "🐸", "🤯", "👀", "💃", "🕺", "😻", "🔥", "🎉", "😎"),
            gradient = 0,
            sounds = mapOf(0 to 6.1f, 2 to 4.2f, 5 to 3.8f, 8 to 5.5f),
        ),
        inWhatsApp = true,
    ),
    StickerPack(
        id = "pack-cafecito",
        name = "Cafecito",
        kind = PackKind.STATIC,
        stickers = stickersWithSounds(
            emojis = listOf("☕", "😌", "🥐", "🍩", "🧋"),
            gradient = 1,
            sounds = mapOf(0 to 3.2f, 2 to 4.6f),
        ),
        inWhatsApp = false,
    ),
    StickerPack(
        id = "pack-memes",
        name = "Memes",
        kind = PackKind.ANIMATED,
        stickers = stickersWithSounds(
            emojis = listOf("🐸", "🐶", "💀", "🗿", "🤡", "👑", "🍿", "🎩"),
            gradient = 2,
            sounds = mapOf(0 to 2.4f, 1 to 3.1f, 2 to 2.8f, 3 to 4.4f, 4 to 3.6f, 5 to 2.9f, 6 to 5.2f, 7 to 3.3f),
        ),
        inWhatsApp = true,
    ),
    StickerPack(
        id = "pack-gatitos",
        name = "Gatitos",
        kind = PackKind.STATIC,
        stickers = stickersWithSounds(
            emojis = listOf("🐱", "😻", "🙀", "😼", "😽", "😾"),
            gradient = 3,
            sounds = emptyMap(),
        ),
        inWhatsApp = false,
    ),
)

fun seedPhotos(): List<MediaSample> = listOf(
    MediaSample("photo-1", MediaKind.PHOTO, "☕", 1, "foto_01.jpg", 78),
    MediaSample("photo-2", MediaKind.PHOTO, "🐱", 3, "foto_02.jpg", 64),
    MediaSample("photo-3", MediaKind.PHOTO, "🌵", 2, "foto_03.jpg", 88),
    MediaSample("photo-4", MediaKind.PHOTO, "🍕", 0, "foto_04.jpg", 72),
    MediaSample("photo-5", MediaKind.PHOTO, "😎", 4, "foto_05.jpg", 81),
    MediaSample("photo-6", MediaKind.PHOTO, "🐶", 5, "foto_06.jpg", 69),
)

fun seedVideos(): List<MediaSample> = listOf(
    MediaSample("video-1", MediaKind.VIDEO, "🐸", 2, "video_01.mp4", 412, seconds = 9f),
    MediaSample("video-2", MediaKind.VIDEO, "💃", 3, "video_02.mp4", 458, seconds = 14f),
    MediaSample("video-3", MediaKind.VIDEO, "🎬", 4, "video_03.mp4", 395, seconds = 7f),
    MediaSample("video-4", MediaKind.VIDEO, "⚽", 5, "video_04.mp4", 440, seconds = 11f),
    MediaSample("video-5", MediaKind.VIDEO, "🎸", 0, "video_05.mp4", 428, seconds = 8f),
    MediaSample("video-6", MediaKind.VIDEO, "🚀", 1, "video_06.mp4", 476, seconds = 16f),
)

fun seedGifs(): List<MediaSample> = listOf(
    MediaSample("gif-1", MediaKind.GIF, "😹", 0, "gif_01.gif", 388, seconds = 6f),
    MediaSample("gif-2", MediaKind.GIF, "🐱", 3, "gif_02.gif", 296, seconds = 4f),
    MediaSample("gif-3", MediaKind.GIF, "🎉", 5, "gif_03.gif", 342, seconds = 8f),
    MediaSample("gif-4", MediaKind.GIF, "👀", 4, "gif_04.gif", 318, seconds = 5f),
    MediaSample("gif-5", MediaKind.GIF, "🌈", 1, "gif_05.gif", 362, seconds = 9f),
    MediaSample("gif-6", MediaKind.GIF, "🐧", 2, "gif_06.gif", 334, seconds = 7f),
)
