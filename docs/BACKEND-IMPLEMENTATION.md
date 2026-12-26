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
+ 7 WhatsApp policy). **On-device QA was executed on BlueStacks 5.22 (Android 9 / API 28,
x86_64, 1280x720, 720x1280 portrait screenshots)** — see "QA results" below and the evidence
screenshots in `docs/qa/`.

Detailed PDF report (Spanish, updated with QA results): `docs/Onda-Backend-Report.pdf`.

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
  `FfmpegStickerExporter` streams raw RGBA frames to the bundled `libffmpeg.so` and lets FFmpeg
  decode/trim/normalize/encode audio. `AudioSourcePreparer` extracts the compressed audio track
  of a video with `MediaExtractor` + `MediaMuxer` to a temp `.m4a` (no decode), or copies a
  picked audio document to cache; FFmpeg then applies `-ss/-t`, `-vn`, mono `loudnorm`,
  `aresample=48000` and `libopus`. See `docs/FFMPEG.md` and `scripts/ffmpeg/build-android.sh`.
- **Persistence** (`data/db/`): Room 2.8.5 via KSP with `pack` + `sticker` entities;
  `OndaRepository.savePack` is transactional, stores files under
  `filesDir/stickers/<packId>/`, regenerates the 96×96 `tray_icon.png` (<= 50 KB) and prunes
  files of deleted stickers. Sticker defaults add 1 emoji and bounded accessibility text.
  `imageDataVersion` increments when stickers or the pack name change. IDs are UUID-based
  (`pack-<uuid>` / `st-<uuid>`).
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
  `nativeLibraryDir` so `ProcessBuilder` can execute it. Debug APK ~25 MB with arm64-v8a and
  x86_64 FFmpeg binaries (3.53 MB / 4.03 MB after adding FFmpeg audio decoders).
- **Debug QA harness**: `app/src/debug/java/com/onda/stickers/qa/QaSmokeSuite.kt` +
  `QaRunnerActivity.kt` (debug-only, not in release). Runs the same checks as the thin
  `androidTest` wrapper `OndaSmokeInstrumentation` via:
  `adb shell am start -n com.onda.stickers/.qa.QaRunnerActivity --es phase main`
  and `--es phase verify_persist` after `am force-stop`.

## QA results (BlueStacks 5.22.166.1003, Android 9 API 28, x86_64)

Environment: BlueStacks Pie64 instance, ADB enabled (`bst.enable_adb_access="1"`), 126 GB virtual
data partition (5.4 GB used). The SDK emulator could not be used on this host (no hardware
acceleration; TCG runs suspended/crashes), so the installed BlueStacks instance was used as
the real Android runtime. Instrumentation test APK installation crashes BlueStacks' UI on a
`.test` package callback (unrelated to Onda), so the identical debug QA suite is launched via
the debug-only `QaRunnerActivity`.

### Automated suite (`phase main`: 8/8 PASS, `phase verify_persist`: 1/1 PASS)

| Check | Result |
| --- | --- |
| `native_ffmpeg_executable` | PASS — `/data/app/.../lib/x86_64/libffmpeg.so` 4.034.536 B, ELF, executable |
| `export_static_photo` | PASS — 512×512 WebP, 12.602 B, Fit→Fill + text + doodle, <= 100 KB |
| `export_animated_gif` | PASS — 512×512 canvas, 12 frames, 1199 ms, min frame 66 ms, 62.210 B, first rect 512×384@(0,64) (transparent borders cropped by libwebp_anim) |
| `export_animated_video_with_track_sound` | PASS — FILL video 1.5 s → 16 frames, 1532 ms, first frame full 512×512, 55.418 B; video-track sound 0.2–1.4 s → 1.20 s, 5.864 B, valid Opus/Ogg |
| `export_wav_sound_with_photo` | PASS — WAV 0.2–1.2 s → 1.00 s Opus, 5.007 B; art 8.800 B |
| `gallery_mediastore_and_decoders` | PASS — 2 photos, 1 GIF, 1 video found in MediaStore; thumbnail 97×211, video frame, 6-frame filmstrip, GIF frame, 64-bucket waveform (max 1.00), GIF duration 1500 ms |
| `room_repository_tray_and_persistence` | PASS — pack `pack-qa-*` saved/reloaded from Room, version 5, 3 stickers, tray 10.204 B |
| `whatsapp_content_provider` | PASS — 1 metadata row, publisher Onda, tray 10.204 B, version 5, 3 sticker rows with emojis/a11y/sound column, assets opened via provider (art 12.602 B, GIF 62.210 B, sound 5.007 B, mime image/png), path traversal rejected |
| `persist_after_restart` (after `am force-stop`) | PASS — pack, 3 stickers, version 5 and tray survived process death; deleted afterwards |

### UI end-to-end flow (adb driven, screenshots in `docs/qa/`)

1. Home empty → create static pack "QAUI" via the new-pack sheet → PackDetail empty.
2. "Agregar sticker" → gallery shows real MediaStore photos (`qa_home_persist.png`,
   `onda_qa_photo.png`, `onda_home.png`) → pick one → Editor 1/2 shows the real photo frame →
   switch to "Llenar" → next → "Saltar sonido — guardar sin audio" → back on PackDetail with
   the real WebP artwork (`docs/qa/02-editor-real-frame.png`).
3. Repeat with the other two photos: 3 stickers, `Agregar a WhatsApp` enabled, tray icon and
   three sticker artworks visible (`docs/qa/03-pack-detail-3-stickers.png`).
4. "Agregar a WhatsApp" → confirmation sheet → "Agregar": since BlueStacks has no WhatsApp
   installed, the bridge shows the real toast "WhatsApp no está instalado en este teléfono."
   and the pack stays in Borrador (`docs/qa/04-whatsapp-missing-toast.png`).
5. `am force-stop` + relaunch: Home reloads QA Smoke pack (tray art, 3 stickers, 1 con sonido)
   from Room (`docs/qa/01-home-after-restart.png`); UI-created QAUI pack also survives
   (`docs/qa/05-home-ui-pack-after-restart.png`).

### Bugs found by real-device QA and fixed

- **Animated GIF first-frame assertion**: libwebp_anim crops fully transparent borders into an
  ANMF sub-rectangle while the canvas remains 512×512; the QA now validates canvas 512×512
  (VP8X), frame rect inside canvas, and full-canvas first frame for opaque FILL video.
- **Video-track sound duration was 0.819 s instead of 1.20 s**: BlueStacks' Android 9
  `OMX.google.aac.decoder` emitted only half the AAC samples (verified with 2.0 s AAC
  assets at 44.1 and 48 kHz: all decoded to ~1.0 s). The export path was changed to avoid
  MediaCodec for source audio: `AudioSourcePreparer` remuxes the compressed audio track with
  MediaMuxer (or copies the picked file), and FFmpeg decodes + trims + normalizes + encodes
  Opus. FFmpeg was rebuilt with audio demuxers/decoders (`mov`, `mp3`, `wav`, `flac`, `ogg`,
  `aac`, `matroska`, `amr`; `aac`, `mp3`, `flac`, `opus`, `vorbis`, `alac`, PCM variants).
  After the fix: video-track sound duration = 1.20 s exactly, WAV = 1.00 s.

### Remaining QA limitations

- Real WhatsApp "Add pack" flow (provider queried by WhatsApp + sound on tap) could not be
  tested: BlueStacks has no WhatsApp account/registration available. The provider contract,
  validator rules, intent building, missing-WhatsApp toast and policy unit tests are covered.
  `adb logcat -s OndaWhatsApp` is ready to capture `validation_error` on a real phone.
- Runtime QA ran on the x86_64 binary (Android 9). The arm64-v8a binary is built from the same
  script/configure but still needs a run on a physical ARM device.
- Editor preview waveform still uses `AudioWaveform` via MediaCodec; on this BlueStacks image
  the AAC decoder quirk affects only the preview (export is now FFmpeg-decoded).
- Animated WebP previews/tray covers rely on `BitmapFactory` decoding the first frame; on
  Android 8.x/9 (API 26–27) this may fall back to the branded placeholder/tray glyph.

## Manual checklist for a physical phone with WhatsApp

1. Install `app/build/outputs/apk/debug/app-debug.apk`, grant gallery permission (test also
   Android 14 "Select photos and videos" partial access).
2. Create static pack, add 3 photos with text/doodle; save; verify "Exportando sticker…",
   real artwork tile, and persistence after force-stop + relaunch.
3. Create animated pack: video clip with sound from video track; verify filmstrip + waveform
   preview + playback, then animates in WhatsApp; repeat with GIF + picked audio file.
4. Add pack to WhatsApp: WhatsApp opens its sheet, confirm, Onda shows "En WhatsApp ✓" only
   after RESULT_OK; verify tray icon and stickers, and sound plays on tap (needs WhatsApp
   >= 2.26.48.10).
5. Rename a pack or delete/add a sticker after it is in WhatsApp: status resets to Borrador,
   `image_data_version` increments in provider metadata, re-adding updates the pack.
6. Test missing WhatsApp, Business-only, both installed, and an old version with a sound pack
   (expect update toast, no intent).
7. Capture `adb logcat -s OndaWhatsApp` on any rejection to read `validation_error`.

## Known limitations / next phase

- No real background removal (Cutout keeps transparency like Fit; ML is phase 2).
- Voice recording still shows "pronto".
- No delete-pack action exists in the current UI (repository method is ready).
- Debug QA harness files live in `app/src/debug` and are not part of release builds.
- Publishing/legal compliance for FFmpeg LGPL remains with the project owner.
