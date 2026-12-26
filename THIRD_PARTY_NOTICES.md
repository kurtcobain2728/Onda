# Third-party notices

Onda bundles the following third-party software on device:

| Component | Version | License | Source |
| --- | --- | --- | --- |
| FFmpeg (minimal LGPL build) | 9.1 | LGPL-2.1-or-later (no GPL/nonfree components enabled) | https://ffmpeg.org/releases/ffmpeg-9.1.tar.xz |
| libwebp | 1.6.0 | BSD-3-Clause | https://github.com/webmproject/libwebp |
| libopus | 1.5.2 | BSD-3-Clause | https://github.com/xiph/opus |

The files `app/src/main/jniLibs/<abi>/libffmpeg.so` are stripped FFmpeg executables statically
linked with libwebp and libopus. The exact build script and configure flags are in
`scripts/ffmpeg/build-android.sh` and `docs/FFMPEG.md`. No FFmpeg source code was modified.
