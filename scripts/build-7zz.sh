#!/usr/bin/env bash
# Builds the official 7-Zip command line tool (7zz) for Android, unmodified, from the ip7z/7zip tag in SEVENZIP_TAG.
# Output: native-out/<abi>/lib7zz.so (named lib*.so so Android installs it next to the app's native libraries).
set -euo pipefail

TAG=${SEVENZIP_TAG:?set SEVENZIP_TAG, e.g. 26.06}
NDK=${ANDROID_NDK_LATEST_HOME:-$(ls -d "${ANDROID_HOME:?}"/ndk/* | sort -V | tail -1)}
BIN=$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin
API=31
OUT=$PWD/native-out
echo "NDK: $NDK"

rm -rf 7zip-src "$OUT"
git clone -q --depth 1 --branch "$TAG" https://github.com/ip7z/7zip 7zip-src
# A tag can be moved; refuse any source that isn't the exact commit we reviewed.
[ "$(git -C 7zip-src rev-parse HEAD)" = d3296e39e1f1f92c7b41c0c3848e65640428d42d ] || { echo "7-Zip $TAG source does not match the pinned commit"; exit 1; }

build() { # abi, clang triple, makefile
  local abi=$1 triple=$2 mak=$3
  echo "=== $abi ==="
  (
    cd 7zip-src/CPP/7zip/Bundles/Alone2
    make -j"$(nproc)" -f ../../"$mak" \
      CC="$BIN/${triple}${API}-clang" \
      CXX="$BIN/${triple}${API}-clang++ -static-libstdc++ -Wl,-z,max-page-size=16384" \
      MY_ARCH= USE_ASM= CFLAGS_WARN=-w CFLAGS_WARN_WALL= LIB2= O="b/$abi"
  )
  mkdir -p "$OUT/$abi"
  "$BIN/llvm-strip" -o "$OUT/$abi/lib7zz.so" "7zip-src/CPP/7zip/Bundles/Alone2/b/$abi/7zz"
  ls -l "$OUT/$abi/lib7zz.so"
  "$BIN/llvm-readelf" -lW "$OUT/$abi/lib7zz.so" | grep -E "LOAD|INTERP" || true
}

build arm64-v8a aarch64-linux-android cmpl_clang_arm64.mak
build x86_64 x86_64-linux-android cmpl_clang_x64.mak
