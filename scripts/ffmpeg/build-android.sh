#!/usr/bin/env bash
# Builds Onda's own LGPL FFmpeg (with libwebp and libopus) for Android and
# copies the resulting executables to app/src/main/jniLibs/<abi>/libffmpeg.so
#
# Requirements:
#   - Android SDK + NDK r29 (ANDROID_NDK_HOME or ANDROID_HOME/ndk/29.*)
#   - CMake + Ninja (Android SDK cmake package or PATH)
#   - POSIX build tools: bash, make, tar, curl, sed, pkg-config
#   - A host C compiler for FFmpeg configure (on Windows/MSYS2: `pacman -S gcc`)
#
# Tested on Windows 11 + MSYS2 (MINGW64) with NDK 29.0.14206865, CMake 3.31.6,
# FFmpeg 9.1, libwebp 1.6.0, libopus 1.5.2. On Linux/macOS it uses the same steps.
#
# Usage:
#   scripts/ffmpeg/build-android.sh [arm64-v8a] [x86_64] [armeabi-v7a]
set -euo pipefail

ANDROID_API=26
FFMPEG_VERSION="${FFMPEG_VERSION:-9.1}"
LIBWEBP_VERSION="${LIBWEBP_VERSION:-1.6.0}"
OPUS_VERSION="${OPUS_VERSION:-1.5.2}"
WORK_DIR="${WORK_DIR:-$HOME/.cache/onda-ffmpeg}"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_DIR="$(cd "$SCRIPT_DIR/../.." && pwd)"

if [ -z "${ANDROID_NDK_HOME:-}" ]; then
  if [ -n "${ANDROID_HOME:-}" ] && [ -d "$ANDROID_HOME/ndk" ]; then
    ANDROID_NDK_HOME="$(ls -d "$ANDROID_HOME"/ndk/* | sort -V | tail -n 1)"
  else
    echo "Set ANDROID_NDK_HOME to your Android NDK directory." >&2
    exit 1
  fi
fi

TC=""
for candidate in "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/windows-x86_64" \
                 "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64" \
                 "$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/darwin-x86_64"; do
  if [ -d "$candidate/bin" ]; then TC="$candidate"; break; fi
done
if [ -z "$TC" ]; then
  echo "Could not find NDK prebuilt toolchain under $ANDROID_NDK_HOME" >&2
  exit 1
fi

path_arg() { # converts a POSIX path to a Windows path for CMake on MSYS2
  if command -v cygpath >/dev/null 2>&1; then cygpath -m "$1"; else echo "$1"; fi
}

CMAKE="${CMAKE:-}"
NINJA="${NINJA:-}"
if [ -z "$CMAKE" ] && [ -n "${ANDROID_HOME:-}" ] && [ -d "$ANDROID_HOME/cmake" ]; then
  CMAKE_BIN="${ANDROID_HOME}/cmake/$(ls "$ANDROID_HOME/cmake" | sort -V | tail -n 1)/bin"
  CMAKE="$CMAKE_BIN/cmake"
  [ -x "$CMAKE_BIN/ninja" ] && NINJA="$CMAKE_BIN/ninja"
fi
CMAKE="${CMAKE:-cmake}"
NINJA="${NINJA:-ninja}"

mkdir -p "$WORK_DIR/src" "$WORK_DIR/build" "$WORK_DIR/prefix"
cd "$WORK_DIR/src"

fetch() { # fetch <url> <archive>
  [ -f "$2" ] || curl -fL --retry 4 -o "$2" "$1"
}

fetch "https://ffmpeg.org/releases/ffmpeg-${FFMPEG_VERSION}.tar.xz" "ffmpeg-${FFMPEG_VERSION}.tar.xz"
fetch "https://github.com/webmproject/libwebp/archive/refs/tags/v${LIBWEBP_VERSION}.tar.gz" "libwebp-${LIBWEBP_VERSION}.tar.gz"
fetch "https://github.com/xiph/opus/releases/download/v${OPUS_VERSION}/opus-${OPUS_VERSION}.tar.gz" "opus-${OPUS_VERSION}.tar.gz"

[ -d "ffmpeg-${FFMPEG_VERSION}" ] || tar -xf "ffmpeg-${FFMPEG_VERSION}.tar.xz"
[ -d "libwebp-${LIBWEBP_VERSION}" ] || tar -xf "libwebp-${LIBWEBP_VERSION}.tar.gz"
[ -d "opus-${OPUS_VERSION}" ] || tar -xf "opus-${OPUS_VERSION}.tar.gz"

build_abi() {
  local ABI="$1" ARCH CPU TRIPLE HOST
  case "$ABI" in
    arm64-v8a) ARCH=aarch64; CPU=armv8-a; TRIPLE=aarch64-linux-android${ANDROID_API}; HOST=aarch64-linux-android ;;
    armeabi-v7a) ARCH=arm; CPU=armv7-a; TRIPLE=armv7a-linux-androideabi${ANDROID_API}; HOST=armv7a-linux-androideabi ;;
    x86_64) ARCH=x86_64; CPU=x86-64; TRIPLE=x86_64-linux-android${ANDROID_API}; HOST=x86_64-linux-android ;;
    *) echo "Unsupported ABI: $ABI" >&2; exit 1 ;;
  esac

  local PREFIX="$WORK_DIR/prefix/$ABI"
  local BUILD="$WORK_DIR/build/$ABI"
  mkdir -p "$PREFIX" "$BUILD"

  local CC="$TC/bin/${TRIPLE}-clang"
  local AR="$TC/bin/llvm-ar" RANLIB="$TC/bin/llvm-ranlib" STRIP="$TC/bin/llvm-strip" NM="$TC/bin/llvm-nm"
  local PREFIX_FOR_CMAKE; PREFIX_FOR_CMAKE="$(path_arg "$PREFIX")"

  echo "=== [$ABI] libopus ${OPUS_VERSION} ==="
  (
    cd "$WORK_DIR/src/opus-${OPUS_VERSION}"
    make distclean >/dev/null 2>&1 || true
    CC="$CC" AR="$AR" RANLIB="$RANLIB" STRIP="$STRIP" NM="$NM" \
      CFLAGS="-O2 -fPIC -D__ANDROID_API__=${ANDROID_API}" \
      ./configure --host="$HOST" --prefix="$PREFIX" \
        --disable-shared --enable-static --disable-doc --disable-extra-programs --disable-fixed-point \
        > "$BUILD/opus-configure.log" 2>&1
    make -j"$(nproc 2>/dev/null || echo 4)" > "$BUILD/opus-make.log" 2>&1
    make install > "$BUILD/opus-install.log" 2>&1
  )

  echo "=== [$ABI] libwebp ${LIBWEBP_VERSION} ==="
  local NINJA_ARG="$NINJA"
  case "$NINJA_ARG" in /*) NINJA_ARG="$(path_arg "$NINJA_ARG")" ;; esac
  "$CMAKE" -G Ninja \
    -DCMAKE_MAKE_PROGRAM="$NINJA_ARG" \
    -DCMAKE_TOOLCHAIN_FILE="$(path_arg "$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake")" \
    -DANDROID_ABI="$ABI" -DANDROID_PLATFORM="android-${ANDROID_API}" \
    -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=OFF \
    -DWEBP_BUILD_ANIM_UTILS=OFF -DWEBP_BUILD_CWEBP=OFF -DWEBP_BUILD_DWEBP=OFF \
    -DWEBP_BUILD_GIF2WEBP=OFF -DWEBP_BUILD_IMG2WEBP=OFF -DWEBP_BUILD_VWEBP=OFF \
    -DWEBP_BUILD_WEBPINFO=OFF -DWEBP_BUILD_WEBPMUX=OFF -DWEBP_BUILD_EXTRAS=OFF \
    -DWEBP_BUILD_LIBWEBPMUX=ON \
    -S "$(path_arg "$WORK_DIR/src/libwebp-${LIBWEBP_VERSION}")" -B "$(path_arg "$BUILD/webp")" \
    > "$BUILD/webp-configure.log" 2>&1
  "$CMAKE" --build "$(path_arg "$BUILD/webp")" -j "$(nproc 2>/dev/null || echo 4)" > "$BUILD/webp-make.log" 2>&1
  "$CMAKE" --install "$(path_arg "$BUILD/webp")" --prefix "$PREFIX_FOR_CMAKE" > "$BUILD/webp-install.log" 2>&1

  # Make pkg-config files point at the real prefix (CMake configure-time prefix may differ on MSYS2).
  for pc in "$PREFIX"/lib/pkgconfig/*.pc; do
    [ -f "$pc" ] || continue
    sed -i "s|^prefix=.*|prefix=$PREFIX_FOR_CMAKE|" "$pc"
  done

  echo "=== [$ABI] FFmpeg ${FFMPEG_VERSION} (LGPL, libwebp + libopus) ==="
  local FF_BUILD="$BUILD/ffmpeg"
  mkdir -p "$FF_BUILD"
  (
    cd "$FF_BUILD"
    export PKG_CONFIG_PATH="$PREFIX/lib/pkgconfig"
    bash "$WORK_DIR/src/ffmpeg-${FFMPEG_VERSION}/configure" \
      --prefix="$PREFIX" \
      --target-os=android \
      --arch="$ARCH" --cpu="$CPU" \
      --enable-cross-compile \
      --host-cc="${HOST_CC:-gcc}" \
      --cc="$CC" --cxx="$CC" \
      --ar="$AR" --ranlib="$RANLIB" --strip="$STRIP" --nm="$NM" \
      --sysroot="$TC/sysroot" \
      --pkg-config="${PKG_CONFIG:-pkg-config}" --pkg-config-flags="--static" \
      --extra-cflags="-O2 -fPIC -I$PREFIX/include" \
      --extra-ldflags="-L$PREFIX/lib -Wl,-z,max-page-size=16384" \
      --extra-libs="-lm" \
      --enable-small --disable-debug --disable-doc --disable-network --disable-autodetect \
      --disable-asm --disable-zlib --disable-bzlib --disable-lzma --disable-iconv \
      --disable-ffplay --disable-ffprobe --disable-everything --enable-ffmpeg \
      --enable-protocol=file,pipe \
      --enable-demuxer=rawvideo,pcm_s16le,mov,mp3,wav,flac,ogg,aac,matroska,amr \
      --enable-muxer=webp,ogg \
      --enable-decoder=rawvideo,pcm_s16le,aac,mp3,mp3float,flac,opus,vorbis,alac,pcm_s16be,pcm_s24le,pcm_s32le,pcm_f32le,pcm_f64le,pcm_u8,pcm_alaw,pcm_mulaw \
      --enable-encoder=libwebp,libwebp_anim,libopus \
      --enable-parser=aac,mpegaudio,opus,flac,vorbis \
      --enable-filter=aresample,loudnorm,anull,aformat,scale,format,atrim,asetpts,null \
      --enable-bsf=opus_metadata \
      --enable-libwebp --enable-libopus \
      > "$FF_BUILD/configure.log" 2>&1
    make -j"$(nproc 2>/dev/null || echo 4)" > "$FF_BUILD/make.log" 2>&1
    "$STRIP" --strip-unneeded "$FF_BUILD/ffmpeg"
  )

  local OUT_DIR="$REPO_DIR/app/src/main/jniLibs/$ABI"
  mkdir -p "$OUT_DIR"
  cp "$FF_BUILD/ffmpeg" "$OUT_DIR/libffmpeg.so"
  echo "Built $OUT_DIR/libffmpeg.so ($(wc -c < "$OUT_DIR/libffmpeg.so") bytes)"
}

ABIS=("$@")
[ ${#ABIS[@]} -gt 0 ] || ABIS=(arm64-v8a x86_64)
for abi in "${ABIS[@]}"; do build_abi "$abi"; done
echo "Done. Binaries copied to app/src/main/jniLibs/<abi>/libffmpeg.so"
