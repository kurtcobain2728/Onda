# Onda backend implementation

Implements all five steps of `docs/BACKEND-HANDOFF.md` on branch `feat/backend`.

## Status

| Step | Deliverable | Status |
| --- | --- | --- |
| 1 | Real gallery (MediaStore photos / videos / GIFs) | Done |
| 2 | Real editor preview (frames, filmstrip, waveform, playback) | Done |
| 3 | Export engine: own LGPL FFmpeg (libwebp anim + libopus) | Done |
| 4 | Persistence: Room + private files, tray icon, metadata | Done |
| 5 | WhatsApp bridge: StickerContentProvider, intent, whitelist, version check | Done |

Verification in this workspace: `:app:testDebugUnitTest` and `:app:assembleDebug` are green
(44 unit tests: 12 original + 7 gallery + 5 waveform + 9 export planner + 4 persistence rules
+ 7 WhatsApp policy). Device/emulator QA is still pending (no accelerated emulator or phone
was attached here); see the checklist below.

Detailed PDF report (Spanish, 29 pages): `docs/Onda-Backend-Report.pdf`.

## Architecture

- **State/UI**: `AppContainer` (`OndaApplication.kt`) builds `OndaDatabase`, `OndaRepository`,
  `FfmpegStickerExporter` and an application `CoroutineScope`. `OndaState` owns UI state,
  loads saved packs from Room on start, and serializes background writes (`persist()` chain +
  `awaitPersistence()` before handing a pack to WhatsApp).
- **Gallery** (`data/media/MediaGallery.kt`): `MediaStoreGallery` queries images (photos and
  GIFs by MIME) and videos; runtime permissions use `READ_MEDIA_*` on API 33+,
  `READ_EXTERNAL_STORAGE` up to 32, and partial access (`READ_MEDIA_VISUAL_USER_SELECTED`) on
  API 34+. `MediaImages`/`MediaFrames` decode thumbnails, frames and filmstrips.
- **Editor preview** (`EditorScreen.kt`): real photo/video/GIF frame on the canvas with
  debounced seeks, six real filmstrip frames, 64-bucket waveform computed by
  `AudioWaveform` (`MediaExtractor` + `MediaCodec` PCM16/float), audio file picker
  (`OpenDocument`, persistable permission), and actual trimmed playback via
  `AudioPreviewPlayer` (`MediaPlayer`).
- **Export engine** (`data/export/`): `ExportPlanner` holds limits/ladders/FFmpeg args/validators;
  `StickerRenderer` composites 512×512 artwork (Fit/Fill/Cutout-as-Fit-with-alpha, doodle, text);
  `FfmpegStickerExporter` streams raw RGBA frames or PCM to the bundled `libffmpeg.so`.
  See `docs/FFMPEG.md` and `scripts/ffmpeg/build-android.sh`.
- **Persistence** (`data/db/`): Room 2.8.5 via KSP with `pack` + `sticker` entities;
  `OndaRepository.savePack` is transactional, stores files under
  `filesDir/stickers/<packId>/`, regenerates the 96×96 `tray_icon.png` (<= 50 KB) and prunes
  files of deleted stickers. Sticker defaults add 1 emoji and bounded accessibility text.
  `imageDataVersion` increments when stickers or the pack name change.
- **WhatsApp** (`whatsapp/StickerContentProvider.kt`, `data/whatsapp/WhatsAppBridge.kt`):
  provider serves `metadata`, `metadata/<id>`, `stickers/<id>`, `stickers_asset/<id>/<file>`
  with the official column names including `sticker_sound_file_name`; assets are opened with
  `AssetFileDescriptor` from app-private files. `WhatsAppBridge` checks installed consumer /
  Business apps, package versions (`>= 2.26.48.10` for sound packs), the official whitelist
  provider, and builds `com.whatsapp.intent.action.ENABLE_STICKER_PACK` intents (specific app
  or chooser). `OndaSheets` launches it with a result launcher: `RESULT_OK` marks the pack as
  in WhatsApp and persists it; canceled/failed attempts show a toast and log `validation_error`.
- **Manifest**: `OndaApplication`, `READ_MEDIA_*` permissions, package `<queries>` for
  `com.whatsapp` / `com.whatsapp.w4b`, exported provider with authority
  `${applicationId}.stickercontentprovider` and `com.whatsapp.sticker.READ`.
- **Packaging**: `packaging.jniLibs.useLegacyPackaging = true` extracts `libffmpeg.so` into
  `nativeLibraryDir` so `ProcessBuilder` can execute it. Debug APK ~24.8 MB with arm64-v8a and
  x86_64 FFmpeg binaries.

## QA checklist (pending on real device / accelerated emulator)

1. Install debug APK, grant gallery permission (full and "Select photos" partial on Android 14+).
2. Create a photo pack, add a sticker with text/doodle; watch "Exportando sticker…", verify the
   tile shows the WebP artwork and the pack survives force-stop + relaunch.
3. Add 3 photos, open "Agregar a WhatsApp", confirm inside WhatsApp; verify no rejection and
   that tray icon + pack appear.
4. Animated pack: 10 s video clip, sound from video track; verify preview waveform, spinner and
   resulting animated WebP; then a GIF with a picked audio file.
5. Static pack with sound: trim to 0.5 s and to 10 s; confirm sound plays on tap in WhatsApp.
6. After a pack is in WhatsApp, rename or add/remove a sticker → status returns to Borrador,
   `image_data_version` increments in the provider metadata, and re-adding updates the pack.
7. Test missing WhatsApp, only Business installed, both installed, and an old WhatsApp version
   with a sound pack (expect the update toast, no intent launch).
8. Run `adb logcat -s OndaWhatsApp` after a rejected pack to read `validation_error`.

## Known limitations / next phase

- No real background removal (Cutout keeps transparency like Fit; ML is phase 2).
- Voice recording still shows "pronto".
- Animated WebP previews/tray covers rely on `BitmapFactory` decoding the first frame; on
  Android 8.x/9 (API 26–27) this may fall back to the branded placeholder/tray glyph.
- No delete-pack action exists in the current UI (repository method is ready).
- Device/emulator runtime QA was not possible in this environment; the FFmpeg pipeline was
  validated with an identical host build and the UI/provider/Room code compiles under AGP 9.5.3.
