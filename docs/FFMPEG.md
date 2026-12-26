# FFmpeg in Onda (own LGPL build)

Onda uses its **own FFmpeg build** (LGPL 2.1+) with **libwebp 1.6.0** and **libopus 1.5.2**,
as chosen for the media engine. FFmpegKit is not used.

## What is built

- **FFmpeg 9.1**, targeted component set:
  - encoders: `libwebp`, `libwebp_anim`, `libopus`
  - muxers: `webp`, `ogg`
  - demuxers: `rawvideo`, `pcm_s16le`, `mov` (mp4/m4a/3gp), `mp3`, `wav`, `flac`, `ogg`, `aac`, `matroska` (webm/mkv), `amr`
  - decoders: `rawvideo`, `pcm_s16le`, `aac`, `mp3`, `mp3float`, `flac`, `opus`, `vorbis`, `alac`,
    `pcm_s16be`, `pcm_s24le`, `pcm_s32le`, `pcm_f32le`, `pcm_f64le`, `pcm_u8`, `pcm_alaw`, `pcm_mulaw`
  - parsers: `aac`, `mpegaudio`, `opus`, `flac`, `vorbis`
  - filters: `loudnorm`, `aresample`, `anull`, `aformat`, `scale`, `format`, `atrim`, `asetpts`, `null`
  - protocols: `file`, `pipe` (`-nostdin` + `pipe:0` stdin)
  - no network, no GPL/nonfree, static libs linked into one stripped PIE executable
- **ABIs packaged in the repo:** `arm64-v8a` and `x86_64` (`app/src/main/jniLibs/<abi>/libffmpeg.so`).
- Build flags: Android API 26, `-Wl,-z,max-page-size=16384` (16 KB page size compatible),
  `--disable-asm` for simple portable builds.
- Size on disk after strip: **arm64-v8a 3.526.960 B (~3,4 MB)**, **x86_64 4.034.536 B (~3,9 MB)**.

The binaries live in `app/src/main/jniLibs/<abi>/libffmpeg.so`. The Gradle config uses
`packaging.jniLibs.useLegacyPackaging = true`, so Android extracts them to
`ApplicationInfo.nativeLibraryDir`, where `FfmpegStickerExporter` runs them with
`ProcessBuilder` (the read-only native lib dir is executable; app-private files are not).

## How the app uses it

`FfmpegStickerExporter` (`app/src/main/java/com/onda/stickers/data/export/`) decides
everything in Kotlin and pipes raw data or passes temp files to FFmpeg:

- **Photo -> static WebP (<= 100 KB)**: the 512x512 frame (Fit/Fill/Cutout placeholder, doodle,
  text overlay) is composited in `StickerRenderer` and sent as a single raw RGBA frame:
  `-f rawvideo -pixel_format rgba -video_size 512x512 -i pipe:0 -frames:v 1 -c:v libwebp -quality Q -preset picture -f webp`.
  `ExportPlanner.staticQualityLadder` (85 -> 1) is tried until the file fits.
- **Video/GIF -> animated WebP (<= 500 KB, <= 10 s)**: frames are extracted with
  `MediaMetadataRetriever` (video) or `Movie` (GIF), composited to 512x512 RGBA and streamed:
  `... -c:v libwebp_anim -quality Q -preset picture -loop 0 -f webp`.
  `ExportPlanner.animatedQualityLadder` reduces fps and quality:
  `15fps/q75 -> 12fps/q55 -> 12fps/q40 -> 10fps/q25 -> 10fps/q15 -> 8fps/q10 -> 6fps/q5 -> 4fps/q3`.
  Every frame is a full canvas; libwebp_anim may crop fully transparent borders into an ANMF
  sub-rectangle (e.g. Fit mode on a 4:3 source yields `512x384@(0,64)` inside a 512x512 canvas).
- **Sound -> Opus in Ogg (<= 256 KB, <= 10 s)**:
  1. `AudioSourcePreparer` builds a plain cache file FFmpeg can read:
     - **Video track**: remuxes the compressed audio track with `MediaExtractor` + `MediaMuxer`
       to a temp `.m4a` (no decode). If remuxing fails it copies the source and relies on `-vn`.
     - **Picked audio file**: copies the document stream to cache with a safe extension.
  2. FFmpeg decodes, trims, normalizes and encodes in one pass:
     `-ss START -i input -t DURATION -vn -ac 1 -af "loudnorm,aresample=48000:async=1:first_pts=0" -c:a libopus -b:a 32k -map_metadata -1 -f ogg out.opus`.
  3. Bitrates 32k -> 24k -> 16k are tried until the output fits.
- Validation before returning files to the UI:
  WebP RIFF/`WEBP` header (+ `ANIM`/`ANMF` chunks for animated), size limits, Ogg/`OpusHead`
  at offset 28, size and Ogg granule duration (minus pre-skip) <= 10 s (`ExportPlanner`).

All of this is offline and on-device; only temp files in cache and the final files under
`filesDir/stickers/<packId>/` are written.

## Rebuilding the binaries

Requirements: Android SDK 37.1 with NDK 29 and CMake 3.31/Ninja; on Windows MSYS2
(`bash`, `make`, `gcc` for the host compiler, `pkgconf`, `diffutils`, `tar`, `curl`).
Set `ANDROID_NDK_HOME` (or `ANDROID_HOME` pointing at the SDK) and run from the repo:

```bash
# MSYS2 MINGW64 shell on Windows, or bash on Linux/macOS
HOST_CC=/usr/bin/gcc ANDROID_NDK_HOME="$LOCALAPPDATA/Android/Sdk/ndk/29.0.14206865" \
  scripts/ffmpeg/build-android.sh arm64-v8a x86_64
```

The script downloads FFmpeg 9.1, libwebp 1.6.0, libopus 1.5.2 into
`~/.cache/onda-ffmpeg`, cross-compiles per ABI, strips, and copies the result to
`app/src/main/jniLibs/<abi>/libffmpeg.so`.

> `armeabi-v7a` is supported by the script too, but is not shipped in this pass
> (only 64-bit ABIs are packaged).

## Verification done

### Host validation (identical configure + component set)

The same configure/components were built for the host and exercised with synthetic raw
RGBA/PCM inputs (libwebp still + alpha, libwebp_anim with `-loop 0` and alpha, libopus +
`loudnorm` + trim, quality/fps ladder fitting under 500 KB).

### On-device QA (BlueStacks 5.22, Android 9 / API 28, x86_64)

Executed on 2026-12-26 with the debug APK using the debug QA harness
(`QaRunnerActivity` + docs/qa screenshots):

- `libffmpeg.so` (4.034.536 B) extracted to `nativeLibraryDir` and executed via ProcessBuilder.
- Static photo (Fit/Fill + text + doodle): 512x512 WebP, 12.602 B, <= 100 KB.
- Animated GIF (Fit, 1.2 s clip): 512x512 canvas, 12 frames, 1199 ms total, min frame 66 ms, 62.210 B.
- Animated video (Fill, 1.5 s clip) + **sound from the video track**: 55.418 B animated WebP,
  16 frames, 1532 ms total, full 512x512 first frame; audio 5.864 B, 1.20 s (exactly the selected
  0.2 s..1.4 s window), validated Opus/Ogg.
- Photo + **WAV audio file** (0.2 s..1.2 s): sound 5.007 B, 1.00 s.
- Gallery MediaStore: photos/GIF/video found, thumbnail, video frame, GIF frame, 6-frame
  filmstrip and 64-bucket waveform all decoded.
- Room repository, tray icon (96x96 PNG), provider metadata/stickers/assets and persistence
  across `am force-stop` all passed.

**BlueStacks codec quirk discovered during QA:** the Android 9 image's
`OMX.google.aac.decoder` emitted only ~half the AAC samples (a 2.0 s AAC file decoded to
~1.0 s). The export path no longer relies on MediaCodec audio decoding: FFmpeg now decodes
the extracted audio file itself, which fixed the 0.819 s bug to the exact 1.20 s expected.
Only the editor preview waveform (`AudioWaveform`) still uses MediaCodec; on this specific
BlueStacks image its AAC preview covers half the clip, while real Android devices with
standard AAC decoders are unaffected.

**Pending:** runtime execution of the `arm64-v8a` binary on a physical ARM phone and the real
WhatsApp add flow (no WhatsApp account is available on BlueStacks; the "WhatsApp not
installed" path and the provider contract were verified instead).

## Licensing

FFmpeg is built without `--enable-gpl` and without `--enable-nonfree`; libwebp and libopus are
BSD-licensed. Onda's build scripts and the exact FFmpeg configure line are included in this
repo for LGPL compliance (source offer). Publishing obligations (notices, source offer,
relinking rights) belong to the project owner.
