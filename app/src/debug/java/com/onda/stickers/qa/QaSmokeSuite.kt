package com.onda.stickers.qa

import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.util.Log
import com.onda.stickers.OndaApplication
import com.onda.stickers.data.export.ExportPlanner
import com.onda.stickers.data.export.ExportedSticker
import com.onda.stickers.data.export.FfmpegStickerExporter
import com.onda.stickers.data.media.AudioWaveform
import com.onda.stickers.data.media.MediaFrames
import com.onda.stickers.data.media.MediaImages
import com.onda.stickers.data.media.MediaStoreGallery
import com.onda.stickers.domain.FrameMode
import com.onda.stickers.domain.MediaItem
import com.onda.stickers.domain.MediaKind
import com.onda.stickers.domain.PackKind
import com.onda.stickers.domain.SoundSource
import com.onda.stickers.domain.Sticker
import com.onda.stickers.domain.StickerPack
import com.onda.stickers.domain.newDraft
import com.onda.stickers.whatsapp.StickerContentProvider
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

/**
 * Debug-only QA suite for the Onda backend. Runs inside the app process on a
 * real Android device (or emulator) and logs PASS/FAIL under tag "OndaSmoke".
 *
 * phase=main           exports static/GIF/video/sound stickers, checks gallery,
 *                      Room repository, tray icon, and the WhatsApp provider.
 * phase=verify_persist run after `am force-stop`; verifies the QA pack survived
 *                      process death and deletes it.
 */
object QaSmokeSuite {
    private const val TAG = "OndaSmoke"

    data class Summary(val passed: Int, val failed: Int, val lines: List<String>)

    fun run(context: Context, phase: String): Summary {
        val lines = ArrayList<String>()
        var passes = 0
        var failures = 0
        fun check(name: String, block: () -> String) {
            try {
                val detail = block()
                passes++
                val line = "PASS $name :: $detail"
                lines += line
                Log.i(TAG, line)
            } catch (t: Throwable) {
                failures++
                val line = "FAIL $name :: ${t.javaClass.simpleName}: ${t.message}"
                lines += line
                Log.e(TAG, line, t)
            }
        }
        try {
            if (phase == "verify_persist") {
                check("persist_after_restart") { verifyPersistence(context) }
            } else {
                runMain(context, ::check)
            }
        } catch (t: Throwable) {
            failures++
            val line = "FATAL $phase :: ${t.javaClass.simpleName}: ${t.message}"
            lines += line
            Log.e(TAG, line, t)
        }
        val summary = "SUMMARY phase=$phase pass=$passes fail=$failures"
        lines += summary
        Log.i(TAG, summary)
        return Summary(passes, failures, lines)
    }

    private fun runMain(context: Context, check: (String, () -> String) -> Unit) {
        val app = context.applicationContext as OndaApplication
        val runId = System.currentTimeMillis().toString().takeLast(8)
        val packId = "pack-qa-$runId"
        val cache = File(context.cacheDir, "qa-$runId").apply { mkdirs() }
        val exports = mutableMapOf<String, ExportedSticker>()
        val repo = app.container.repository

        runBlocking {
            repo.loadPacks()
                .filter { it.id.startsWith("pack-qa-") || it.name.startsWith("QA Smoke") }
                .forEach { repo.deletePack(it.id) }
        }

        check("native_ffmpeg_executable") {
            val bin = File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
            require(bin.isFile) { "missing ${bin.absolutePath}" }
            require(bin.canExecute()) { "not executable: ${bin.absolutePath}" }
            val bytes = bin.readBytes()
            require(bytes.size > 1_000_000) { "suspiciously small: ${bytes.size}" }
            require(String(bytes, 0, 4, Charsets.US_ASCII) == "\u007fELF") { "not ELF" }
            "path=${bin.absolutePath} size=${bytes.size}"
        }

        check("export_static_photo") {
            val photo = File(cache, "qa_photo.png").also { createPhoto(it) }
            val draft = newDraft(
                packId = packId,
                media = MediaItem(
                    id = "qa-photo",
                    kind = MediaKind.PHOTO,
                    label = "qa_photo.png",
                    uri = Uri.fromFile(photo).toString(),
                    mimeType = "image/png",
                ),
            ).copy(
                frameMode = FrameMode.FILL,
                textOverlay = "HOLA ONDA",
                doodle = true,
                soundEnabled = false,
            )
            val exported = runBlocking { FfmpegStickerExporter(context).export(draft, "st-qa-static") }
            exports["static"] = exported
            val file = File(exported.artPath)
            require(file.isFile) { "missing ${file.absolutePath}" }
            val bytes = file.readBytes()
            require(ExportPlanner.isValidWebp(bytes, animated = false)) { "invalid WebP header" }
            require(bytes.size <= ExportPlanner.limitBytes(PackKind.STATIC)) { "too big: ${bytes.size}" }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("bitmap decode failed")
            require(bmp.width == 512 && bmp.height == 512) { "wrong size ${bmp.width}x${bmp.height}" }
            bmp.recycle()
            require(exported.soundPath == null && !exported.hasSound) { "unexpected sound" }
            "art=${file.name} size=${bytes.size}B dims=512x512"
        }

        check("export_animated_gif") {
            val gif = File(cache, "qa_anim.gif").also { copyAsset(context, "smoke.gif", it) }
            val draft = newDraft(
                packId = packId,
                media = MediaItem(
                    id = "qa-gif",
                    kind = MediaKind.GIF,
                    label = "qa_anim.gif",
                    uri = Uri.fromFile(gif).toString(),
                    mimeType = "image/gif",
                ),
            ).copy(clipStart = 0f, clipEnd = 1.2f, soundEnabled = false)
            val exported = runBlocking { FfmpegStickerExporter(context).export(draft, "st-qa-gif") }
            exports["gif"] = exported
            val bytes = File(exported.artPath).readBytes()
            require(ExportPlanner.isValidWebp(bytes, animated = true)) { "not animated WebP" }
            require(bytes.size <= ExportPlanner.limitBytes(PackKind.ANIMATED)) { "too big: ${bytes.size}" }
            val stats = parseWebpStats(bytes)
            require(stats.canvasWidth == 512 && stats.canvasHeight == 512) {
                "canvas=${stats.canvasWidth}x${stats.canvasHeight}"
            }
            require(stats.frames >= 2) { "frames=${stats.frames}" }
            require(stats.totalMs in 1..10_000) { "duration=${stats.totalMs}" }
            require(stats.minFrameMs >= 8) { "min frame duration=${stats.minFrameMs}" }
            require(stats.firstFrameInsideCanvas && stats.firstFrameWidth > 0 && stats.firstFrameHeight > 0) {
                "first frame rect out of canvas: ${stats.firstFrameRect}"
            }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("bitmap decode failed")
            require(bmp.width == 512 && bmp.height == 512) { "wrong size ${bmp.width}x${bmp.height}" }
            bmp.recycle()
            "art=${File(exported.artPath).name} size=${bytes.size}B canvas=${stats.canvasWidth}x${stats.canvasHeight} frames=${stats.frames} dur=${stats.totalMs}ms minFrame=${stats.minFrameMs}ms firstRect=${stats.firstFrameRect}"
        }

        check("export_animated_video_with_track_sound") {
            val mp4 = File(cache, "qa_video.mp4").also { copyAsset(context, "smoke_av.mp4", it) }
            val draft = newDraft(
                packId = packId,
                media = MediaItem(
                    id = "qa-video",
                    kind = MediaKind.VIDEO,
                    label = "qa_video.mp4",
                    uri = Uri.fromFile(mp4).toString(),
                    mimeType = "video/mp4",
                    durationMs = 2000L,
                ),
            ).copy(
                clipStart = 0f,
                clipEnd = 1.5f,
                frameMode = FrameMode.FILL,
                soundEnabled = true,
                soundSource = SoundSource.VIDEO_TRACK,
                soundStart = 0.2f,
                soundEnd = 1.4f,
            )
            val exported = runBlocking { FfmpegStickerExporter(context).export(draft, "st-qa-video") }
            exports["video"] = exported
            val artBytes = File(exported.artPath).readBytes()
            require(ExportPlanner.isValidWebp(artBytes, animated = true)) { "not animated WebP" }
            require(artBytes.size <= ExportPlanner.limitBytes(PackKind.ANIMATED)) { "art too big: ${artBytes.size}" }
            val stats = parseWebpStats(artBytes)
            require(stats.canvasWidth == 512 && stats.canvasHeight == 512) {
                "canvas=${stats.canvasWidth}x${stats.canvasHeight}"
            }
            require(stats.frames >= 2) { "frames=${stats.frames}" }
            require(stats.firstFrameFullCanvas) { "opaque FILL first frame is not full canvas: ${stats.firstFrameRect}" }
            val soundPath = exported.soundPath ?: error("missing sound")
            val soundBytes = File(soundPath).readBytes()
            require(ExportPlanner.isValidOpusOgg(soundBytes)) { "invalid Opus/Ogg" }
            require(soundBytes.size <= ExportPlanner.SOUND_LIMIT_BYTES) { "sound too big: ${soundBytes.size}" }
            val dur = ExportPlanner.opusDurationSeconds(soundBytes) ?: error("no sound duration")
            require(dur in 0.9f..1.5f) { "sound duration=$dur" }
            "art=${artBytes.size}B frames=${stats.frames} dur=${stats.totalMs}ms firstRect=${stats.firstFrameRect} sound=${soundBytes.size}B soundDur=${"%.2f".format(dur)}s"
        }

        check("export_wav_sound_with_photo") {
            val photo = File(cache, "qa_photo.png")
            val wav = File(cache, "qa_tone.wav").also { createWav(it) }
            val draft = newDraft(
                packId = packId,
                media = MediaItem(
                    id = "qa-photo-sound",
                    kind = MediaKind.PHOTO,
                    label = "qa_photo.png",
                    uri = Uri.fromFile(photo).toString(),
                    mimeType = "image/png",
                ),
            ).copy(
                frameMode = FrameMode.FIT,
                textOverlay = "SONIDO",
                soundEnabled = true,
                soundSource = SoundSource.AUDIO_FILE,
                audioUri = Uri.fromFile(wav).toString(),
                audioLabel = "qa_tone.wav",
                soundStart = 0.2f,
                soundEnd = 1.2f,
            )
            val exported = runBlocking { FfmpegStickerExporter(context).export(draft, "st-qa-sound") }
            exports["sound"] = exported
            val soundPath = exported.soundPath ?: error("missing sound")
            val soundBytes = File(soundPath).readBytes()
            require(ExportPlanner.isValidOpusOgg(soundBytes)) { "invalid Opus/Ogg" }
            require(soundBytes.size <= ExportPlanner.SOUND_LIMIT_BYTES) { "sound too big: ${soundBytes.size}" }
            val dur = ExportPlanner.opusDurationSeconds(soundBytes) ?: error("no sound duration")
            require(dur in 0.9f..1.3f) { "sound duration=$dur" }
            val artBytes = File(exported.artPath).readBytes()
            require(ExportPlanner.isValidWebp(artBytes, animated = false)) { "invalid art" }
            "art=${artBytes.size}B sound=${soundBytes.size}B soundDur=${"%.2f".format(dur)}s"
        }

        check("gallery_mediastore_and_decoders") {
            val photos = runBlocking { MediaStoreGallery(context).load(MediaKind.PHOTO, 100) }
            val photo = photos.firstOrNull { it.label == "onda_qa_photo.png" }
                ?: error("onda_qa_photo.png not found; labels=${photos.take(6).map { it.label }}")
            val gifs = runBlocking { MediaStoreGallery(context).load(MediaKind.GIF, 100) }
            val gif = gifs.firstOrNull { it.label == "onda_qa_anim.gif" }
                ?: error("onda_qa_anim.gif not found; labels=${gifs.take(6).map { it.label }}")
            val videos = runBlocking { MediaStoreGallery(context).load(MediaKind.VIDEO, 100) }
            val video = videos.firstOrNull { it.label == "onda_qa_video.mp4" }
                ?: error("onda_qa_video.mp4 not found; labels=${videos.take(6).map { it.label }}")
            require(video.durationMs != null && video.durationMs in 1500L..2500L) { "video duration=${video.durationMs}" }
            val thumb = runBlocking { MediaImages.thumbnail(context, photo.uri!!, 160) }
                ?: error("photo thumbnail failed")
            val videoFrame = runBlocking { MediaFrames.frame(context, video.uri!!, MediaKind.VIDEO, 500L, 256) }
                ?: error("video frame extraction failed")
            val filmstrip = runBlocking { MediaFrames.filmstrip(context, video.uri!!, MediaKind.VIDEO, video.durationMs, 6, 160) }
            require(filmstrip.size == 6) { "filmstrip frames=${filmstrip.size}" }
            val gifFrame = runBlocking { MediaFrames.frame(context, gif.uri!!, MediaKind.GIF, 200L, 256) }
                ?: error("gif frame failed")
            val amps = runBlocking { AudioWaveform.extract(context, video.uri!!, 10f, 64) }
            require(amps.size == 64) { "waveform buckets=${amps.size}" }
            require(amps.any { it > 0.05f }) { "waveform is silent" }
            val gifDuration = runBlocking { MediaFrames.durationMs(context, gif.uri!!, MediaKind.GIF) }
            require(gifDuration != null && gifDuration > 0) { "gif duration=$gifDuration" }
            thumb.recycle(); videoFrame.recycle(); gifFrame.recycle(); filmstrip.forEach { it.recycle() }
            "photos=${photos.size} gifs=${gifs.size} videos=${videos.size} thumb=${thumb.width}x${thumb.height} waveformMax=${"%.2f".format(amps.max())} gifDur=${gifDuration}ms"
        }

        check("room_repository_tray_and_persistence") {
            val staticArt = exports["static"]?.artPath ?: error("static export missing")
            val gifArt = exports["gif"]?.artPath ?: error("gif export missing")
            val soundArt = exports["sound"]?.artPath ?: error("sound export missing")
            val soundPath = exports["sound"]?.soundPath ?: error("sound export missing")
            val pack = StickerPack(
                id = packId,
                name = "QA Smoke $runId",
                kind = PackKind.STATIC,
                stickers = listOf(
                    Sticker(
                        id = "st-qa-1",
                        hasSound = false,
                        textOverlay = "HOLA ONDA",
                        doodle = true,
                        frameMode = FrameMode.FILL,
                        artPath = staticArt,
                        emojis = listOf("📷"),
                        accessibilityText = "HOLA ONDA",
                    ),
                    Sticker(
                        id = "st-qa-2",
                        hasSound = false,
                        frameMode = FrameMode.FIT,
                        artPath = gifArt,
                        emojis = listOf("✨"),
                        accessibilityText = "qa_anim.gif",
                    ),
                    Sticker(
                        id = "st-qa-3",
                        hasSound = true,
                        soundSeconds = 1.0f,
                        textOverlay = "SONIDO",
                        frameMode = FrameMode.FIT,
                        artPath = soundArt,
                        soundPath = soundPath,
                        emojis = listOf("🎬"),
                        accessibilityText = "qa_tone.wav",
                    ),
                ),
                inWhatsApp = false,
                imageDataVersion = 5L,
            )
            val saved = runBlocking { repo.savePack(pack, regenerateTray = true) }
            val tray = File(saved.trayIconPath ?: error("missing tray path"))
            require(tray.isFile) { "tray icon missing: ${tray.absolutePath}" }
            require(tray.length() in 1..50L * 1024L) { "tray size=${tray.length()}" }
            val trayBmp = BitmapFactory.decodeFile(tray.absolutePath) ?: error("tray decode failed")
            require(trayBmp.width == 96 && trayBmp.height == 96) { "tray size=${trayBmp.width}x${trayBmp.height}" }
            trayBmp.recycle()
            val png = tray.readBytes()
            require(png.size >= 8 && (png[0].toInt() and 0xFF) == 0x89 && png[1].toInt() == 0x50) { "tray is not PNG" }
            val reloaded = runBlocking { repo.loadPacks() }.firstOrNull { it.id == packId }
                ?: error("pack not reloaded from Room")
            require(reloaded.name == pack.name && reloaded.stickers.size == 3) { "reloaded mismatch" }
            require(reloaded.imageDataVersion == 5L) { "version=${reloaded.imageDataVersion}" }
            require(reloaded.trayIconPath == tray.absolutePath) { "tray path mismatch" }
            require(reloaded.stickers[2].soundPath == soundPath && reloaded.stickers[2].hasSound) { "sound sticker mismatch" }
            require(reloaded.stickers.map { it.emojis } == listOf(listOf("📷"), listOf("✨"), listOf("🎬"))) { "emojis mismatch" }
            require(reloaded.stickers.map { it.accessibilityText } == listOf("HOLA ONDA", "qa_anim.gif", "qa_tone.wav")) { "a11y mismatch" }
            "pack=$packId version=${reloaded.imageDataVersion} stickers=${reloaded.stickers.size} tray=${tray.length()}B"
        }

        check("whatsapp_content_provider") {
            val resolver = context.contentResolver
            val authority = context.packageName + StickerContentProvider.AUTHORITY_SUFFIX
            val metadata = Uri.parse("content://$authority/${StickerContentProvider.METADATA}")
            val metaRows = resolver.query(metadata, null, null, null, null)?.use { it.toMaps() }
                ?: error("metadata query returned null")
            val row = metaRows.firstOrNull { it["sticker_pack_identifier"] == packId }
                ?: error("pack $packId missing in metadata (${metaRows.size} rows)")
            require(row["sticker_pack_name"] == "QA Smoke ${packId.takeLast(8)}") { "name=${row["sticker_pack_name"]}" }
            require(row["sticker_pack_publisher"] == StickerContentProvider.PUBLISHER) { "publisher=${row["sticker_pack_publisher"]}" }
            require(row["sticker_pack_icon"] == "tray_icon.png") { "tray=${row["sticker_pack_icon"]}" }
            require(row["image_data_version"] == "5") { "version=${row["image_data_version"]}" }
            require(row["animated_sticker_pack"] == "0") { "animated=${row["animated_sticker_pack"]}" }
            require(row["whatsapp_will_not_cache_stickers"] == "0") { "avoid_cache=${row["whatsapp_will_not_cache_stickers"]}" }

            val single = resolver.query(
                Uri.parse("content://$authority/${StickerContentProvider.METADATA}/$packId"),
                null, null, null, null,
            )?.use { it.toMaps() } ?: error("single metadata null")
            require(single.size == 1) { "single metadata rows=${single.size}" }

            val stickersUri = Uri.parse("content://$authority/${StickerContentProvider.STICKERS}/$packId")
            val stickerRows = resolver.query(stickersUri, null, null, null, null)?.use { it.toMaps() }
                ?: error("stickers query null")
            require(stickerRows.size == 3) { "sticker rows=${stickerRows.size}" }
            require(stickerRows[0]["sticker_file_name"] == "st-qa-static.webp") { "file0=${stickerRows[0]["sticker_file_name"]}" }
            require(stickerRows[1]["sticker_file_name"] == "st-qa-gif.webp") { "file1=${stickerRows[1].values}" }
            require(stickerRows[2]["sticker_file_name"] == "st-qa-sound.webp") { "file2=${stickerRows[2].values}" }
            require(stickerRows[2]["sticker_sound_file_name"] == "st-qa-sound_sound.opus") { "sound=${stickerRows[2]["sticker_sound_file_name"]}" }
            require(stickerRows[0]["sticker_sound_file_name"] == null) { "unexpected sound on sticker 0" }
            require(stickerRows[0]["sticker_emoji"] == "📷") { "emoji0=${stickerRows[0]["sticker_emoji"]}" }
            require(stickerRows[2]["sticker_accessibility_text"] == "qa_tone.wav") { "a11y=${stickerRows[2]["sticker_accessibility_text"]}" }

            fun assetBytes(name: String): ByteArray {
                val uri = Uri.parse("content://$authority/${StickerContentProvider.STICKERS_ASSET}/$packId/$name")
                return resolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("asset $name could not be opened")
            }
            val artBytes = assetBytes("st-qa-static.webp")
            require(ExportPlanner.isValidWebp(artBytes, animated = false)) { "provider art invalid" }
            val gifBytes = assetBytes("st-qa-gif.webp")
            require(ExportPlanner.isValidWebp(gifBytes, animated = true)) { "provider gif invalid" }
            val trayBytes = assetBytes("tray_icon.png")
            require(trayBytes.size >= 8 && (trayBytes[0].toInt() and 0xFF) == 0x89 && trayBytes[1].toInt() == 0x50) { "provider tray not PNG" }
            val soundBytes = assetBytes("st-qa-sound_sound.opus")
            require(ExportPlanner.isValidOpusOgg(soundBytes)) { "provider sound invalid" }
            val type = resolver.getType(
                Uri.parse("content://$authority/${StickerContentProvider.STICKERS_ASSET}/$packId/tray_icon.png"),
            )
            require(type == "image/png") { "tray mime=$type" }
            val badUri = Uri.parse("content://$authority/${StickerContentProvider.STICKERS_ASSET}/$packId/..%2F..%2Fshared_prefs%2Fx.xml")
            val bad = runCatching { resolver.openInputStream(badUri)?.use { it.readBytes() } }.getOrNull()
            require(bad == null) { "path traversal returned data" }
            "metadata=${metaRows.size} rows pack=${row["sticker_pack_name"]} stickers=${stickerRows.size} art=${artBytes.size}B gif=${gifBytes.size}B tray=${trayBytes.size}B sound=${soundBytes.size}B mime=$type"
        }

        Log.i(TAG, "QA pack kept for persistence phase: $packId")
    }

    private fun verifyPersistence(context: Context): String {
        val app = context.applicationContext as OndaApplication
        val repo = app.container.repository
        val packs = runBlocking { repo.loadPacks() }
        val pack = packs.firstOrNull { it.id.startsWith("pack-qa-") || it.name.startsWith("QA Smoke") }
            ?: error("QA pack did not survive process restart; packs=${packs.map { it.id }}")
        require(pack.stickers.size == 3) { "stickers=${pack.stickers.size}" }
        val tray = File(pack.trayIconPath ?: error("missing tray path"))
        require(tray.isFile && tray.length() <= 50L * 1024L) { "tray missing/too big" }
        pack.stickers.forEach { sticker ->
            val art = File(sticker.artPath ?: error("missing artPath"))
            require(art.isFile) { "missing art ${art.absolutePath}" }
        }
        val traySize = tray.length()
        val sound = File(pack.stickers.first { it.hasSound }.soundPath ?: error("missing soundPath"))
        require(sound.isFile) { "missing sound file" }
        runBlocking { repo.deletePack(pack.id) }
        val after = runBlocking { repo.loadPacks() }.any { it.id == pack.id }
        require(!after) { "pack still present after deletePack" }
        return "pack=${pack.id} stickers=${pack.stickers.size} version=${pack.imageDataVersion} tray=${traySize}B deleted_after_check=true"
    }

    // ------------------------------------------------------------------ helpers

    private fun copyAsset(context: Context, name: String, out: File) {
        context.assets.open(name).use { input -> out.outputStream().use { input.copyTo(it) } }
    }

    private fun createPhoto(out: File) {
        val bmp = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(
            0f, 0f, 640f, 480f,
            intArrayOf(Color.rgb(255, 92, 57), Color.rgb(255, 161, 30), Color.rgb(124, 77, 255)),
            null, Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, 640f, 480f, paint)
        paint.shader = null
        paint.color = Color.rgb(11, 127, 111)
        canvas.drawCircle(470f, 120f, 95f, paint)
        paint.color = Color.WHITE
        paint.textSize = 54f
        paint.typeface = Typeface.DEFAULT_BOLD
        canvas.drawText("ONDA QA", 60f, 340f, paint)
        FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
    }

    private fun createWav(out: File) {
        val sampleRate = 48_000
        val samples = (sampleRate * 1.6f).toInt()
        val dataSize = samples * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1)
            putShort(1)
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()
        val pcm = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until samples) {
            val t = i.toFloat() / sampleRate
            val sample = (sin(2.0 * PI * 440.0 * t) * 0.6 * 32767.0).toInt().coerceIn(-32768, 32767)
            pcm.putShort(sample.toShort())
        }
        FileOutputStream(out).use {
            it.write(header)
            it.write(pcm.array())
        }
    }

    private fun Cursor.toMaps(): List<Map<String, String?>> {
        val rows = ArrayList<Map<String, String?>>()
        while (moveToNext()) {
            val row = HashMap<String, String?>()
            for (i in 0 until columnCount) {
                row[getColumnName(i)] = if (isNull(i)) null else getString(i)
            }
            rows += row
        }
        return rows
    }

    private data class WebpStats(
        val canvasWidth: Int,
        val canvasHeight: Int,
        val frames: Int,
        val totalMs: Int,
        val minFrameMs: Int,
        val firstFrameWidth: Int,
        val firstFrameHeight: Int,
        val firstFrameX: Int,
        val firstFrameY: Int,
    ) {
        val firstFrameInsideCanvas: Boolean
            get() = firstFrameX >= 0 && firstFrameY >= 0 &&
                firstFrameX + firstFrameWidth <= canvasWidth &&
                firstFrameY + firstFrameHeight <= canvasHeight
        val firstFrameFullCanvas: Boolean
            get() = firstFrameX == 0 && firstFrameY == 0 &&
                firstFrameWidth == canvasWidth && firstFrameHeight == canvasHeight
        val firstFrameRect: String get() = "${firstFrameWidth}x$firstFrameHeight@($firstFrameX,$firstFrameY)"
    }

    private fun parseWebpStats(bytes: ByteArray): WebpStats {
        var offset = 12
        var frames = 0
        var total = 0
        var minDur = Int.MAX_VALUE
        var canvasW = 0
        var canvasH = 0
        var firstX = -1
        var firstY = -1
        var firstW = 0
        var firstH = 0
        while (offset + 8 <= bytes.size) {
            val id = String(bytes, offset, 4, Charsets.US_ASCII)
            var size = 0
            for (i in 0 until 4) size = size or ((bytes[offset + 4 + i].toInt() and 0xFF) shl (8 * i))
            val data = offset + 8
            if (id == "VP8X" && data + 10 <= bytes.size) {
                canvasW = ((bytes[data + 4].toInt() and 0xFF) or
                    ((bytes[data + 5].toInt() and 0xFF) shl 8) or
                    ((bytes[data + 6].toInt() and 0xFF) shl 16)) + 1
                canvasH = ((bytes[data + 7].toInt() and 0xFF) or
                    ((bytes[data + 8].toInt() and 0xFF) shl 8) or
                    ((bytes[data + 9].toInt() and 0xFF) shl 16)) + 1
            }
            if (id == "ANMF" && data + 16 <= bytes.size) {
                frames++
                val dur = (bytes[data + 12].toInt() and 0xFF) or
                    ((bytes[data + 13].toInt() and 0xFF) shl 8) or
                    ((bytes[data + 14].toInt() and 0xFF) shl 16)
                total += dur
                minDur = minOf(minDur, dur)
                if (frames == 1) {
                    firstX = ((bytes[data].toInt() and 0xFF) or
                        ((bytes[data + 1].toInt() and 0xFF) shl 8) or
                        ((bytes[data + 2].toInt() and 0xFF) shl 16)) * 2
                    firstY = ((bytes[data + 3].toInt() and 0xFF) or
                        ((bytes[data + 4].toInt() and 0xFF) shl 8) or
                        ((bytes[data + 5].toInt() and 0xFF) shl 16)) * 2
                    firstW = ((bytes[data + 6].toInt() and 0xFF) or
                        ((bytes[data + 7].toInt() and 0xFF) shl 8) or
                        ((bytes[data + 8].toInt() and 0xFF) shl 16)) + 1
                    firstH = ((bytes[data + 9].toInt() and 0xFF) or
                        ((bytes[data + 10].toInt() and 0xFF) shl 8) or
                        ((bytes[data + 11].toInt() and 0xFF) shl 16)) + 1
                }
            }
            val next = data.toLong() + size.toLong() + (size and 1)
            if (next > bytes.size) break
            offset = next.toInt()
        }
        return WebpStats(
            canvasWidth = canvasW,
            canvasHeight = canvasH,
            frames = frames,
            totalMs = total,
            minFrameMs = if (frames == 0) 0 else minDur,
            firstFrameWidth = firstW,
            firstFrameHeight = firstH,
            firstFrameX = firstX,
            firstFrameY = firstY,
        )
    }
}
