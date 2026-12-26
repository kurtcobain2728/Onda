# FFmpeg in Onda (own LGPL build)

Onda uses its **own FFmpeg build** (LGPL 2.1+) with **libwebp 1.6.0** and **libopus 1.5.2**,
as chosen for the media engine. FFmpegKit is not used.

## What is built

- **FFmpeg 9.1**, minimal component set:
  - encoders: `libwebp`, `libwebp_anim`, `libopus`
  - muxers: `webp`, `ogg`
  - decoders/demuxers: `rawvideo`, `pcm_s16le`
  - filters: `loudnorm`, `aresample`, `anull`, `aformat`, `scale`, `format`, `atrim`, `asetpts`, `null`
  - protocols: `file`, `pipe` (`-nostdin` + `pipe:0` stdin)
  - no network, no GPL/nonfree, static libs linked into one stripped PIE executable
- **ABIs packaged in the repo:** `arm64-v8a` and `x86_64` (`app/src/main/jniLibs/<abi>/libffmpeg.so`).
- Build flags: Android API 26, `-Wl,-z,max-page-size=16384` (16 KB page size compatible),
  `--disable-asm` for simple portable builds.

The binaries live in `app/src/main/jniLibs/<abi>/libffmpeg.so`. The Gradle config uses
`packaging.jniLibs.useLegacyPackaging = true`, so Android extracts them to
`ApplicationInfo.nativeLibraryDir`, where `FfmpegStickerExporter` runs them with
`ProcessBuilder` (the read-only native lib dir is executable; app-private files are not).

## How the app uses it

`FfmpegStickerExporter` (`app/src/main/java/com/onda/stickers/data/export/`) decides
everything in Kotlin and pipes raw data to FFmpeg:

- **Photo → static WebP (≤ 100 KB)**: the 512×512 frame (Fit/Fill/Cutout placeholder, doodle,
  text overlay) is composited in `StickerRenderer` and sent as a single raw RGBA frame:
  `-f rawvideo -pixel_format rgba -video_size 512x512 -i pipe:0 -frames:v 1 -c:v libwebp -quality Q -preset picture -f webp`.
  `ExportPlanner.staticQualityLadder` (85 → 8) is tried until the file fits.
- **Video/GIF → animated WebP (≤ 500 KB, ≤ 10 s)**: frames are extracted with
  `MediaMetadataRetriever` (video) or `Movie` (GIF), composited to 512×512 RGBA and streamed:
  `... -c:v libwebp_anim -quality Q -preset picture -loop 0 -f webp`.
  `ExportPlanner.animatedQualityLadder` reduces fps and quality:
  `15fps/q75 → 12fps/q55 → 12fps/q40 → 10fps/q25 → 10fps/q15 → 8fps/q10 → 6fps/q5`.
  Every frame is a full canvas, so the first frame is the complete image (loop rest state).
- **Sound → Opus in Ogg (≤ 256 KB, ≤ 10 s)**: `AudioPcm` decodes the chosen source's audio
  track (video track or picked audio file) to a temporary PCM16 file with `MediaExtractor` +
  `MediaCodec`, then FFmpeg runs the official recipe with trimming:
  `-f s16le -ar SR -ac CH -ss START -t DURATION -i pcm -ac 1 -af "loudnorm,aresample=48000:async=1:first_pts=0" -c:a libopus -b:a 32k -map_metadata -1 -f ogg`.
  Bitrates 32k → 24k → 16k are tried until the output fits.
- Validation before returning files to the UI:
  WebP RIFF/`WEBP` header (+ `ANIM`/`ANMF` chunks for animated), size limits, Ogg/`OpusHead`
  header, size and Ogg granule duration ≤ 10 s (`ExportPlanner`).

All of this is offline and on-device; only the temp PCM cache file and the final files under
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

## Verification done in this environment

- Cross-compiled and stripped: `arm64-v8a` 2.6 MB, `x86_64` 3.1 MB, ELF PIE, 16 KB aligned,
  only `libc.so` / `libm.so` dependencies.
- The exact same configure + component set was built for the host and exercised with
  synthetic raw RGBA/PCM inputs (libwebp still + alpha, libwebp_anim with `-loop 0` and alpha,
  libopus + `loudnorm` + trim, quality/fps ladder fitting under 500 KB).
- Device/emulator runtime QA (executing `libffmpeg.so` from `nativeLibraryDir` on Android)
  is still pending on real hardware.

## Licensing

FFmpeg is built without `--enable-gpl` and without `--enable-nonfree`; libwebp and libopus are
BSD-licensed. Onda's build scripts and the exact FFmpeg configure line are included in this
repo for LGPL compliance (source offer). Publishing obligations (notices, source offer,
relinking rights) belong to the project owner.
