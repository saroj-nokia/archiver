#!/usr/bin/env bash
# Builds payload-dumper-go (Apache-2.0) for Android from pinned source, with liblzma (xz) built from pinned source too.
# Output: payload-out/<abi>/libpayload.so (named lib*.so so Android installs it beside the app's native libraries).
set -euo pipefail

PDG_COMMIT=c3a50ba8d784764c06143c1f82971cd81a77f9d6   # ssut/payload-dumper-go, reviewed
XZ_COMMIT=4ff438ec456af147cd881dc2e168c7d555ef5b51    # tukaani-project/xz v5.8.5
NDK=${ANDROID_NDK_LATEST_HOME:-$(ls -d "${ANDROID_HOME:?}"/ndk/* | sort -V | tail -1)}
BIN=$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin
API=31
ROOT=$PWD
OUT=$ROOT/payload-out
echo "NDK: $NDK"; go version

fetch() { # url commit dir
  rm -rf "$3"; mkdir "$3"
  git -C "$3" init -q
  git -C "$3" fetch -q --depth 1 "$1" "$2"
  git -C "$3" checkout -q FETCH_HEAD
  [ "$(git -C "$3" rev-parse HEAD)" = "$2" ] || { echo "$1 does not match pinned commit"; exit 1; }
}
rm -rf "$OUT" xz-build xz-install
fetch https://github.com/ssut/payload-dumper-go "$PDG_COMMIT" payload-src
fetch https://github.com/tukaani-project/xz "$XZ_COMMIT" xz-src

build() { # abi triple goarch
  local abi=$1 triple=$2 goarch=$3 prefix=$ROOT/xz-install/$1
  echo "=== $abi ==="
  cmake -S xz-src -B "xz-build/$abi" \
    -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" -DANDROID_ABI="$abi" -DANDROID_PLATFORM=android-$API \
    -DCMAKE_BUILD_TYPE=Release -DBUILD_SHARED_LIBS=OFF -DCMAKE_POSITION_INDEPENDENT_CODE=ON -DCMAKE_INSTALL_PREFIX="$prefix" \
    -DXZ_TOOL_XZ=OFF -DXZ_TOOL_XZDEC=OFF -DXZ_TOOL_LZMADEC=OFF -DXZ_TOOL_LZMAINFO=OFF -DXZ_TOOL_SCRIPTS=OFF \
    -DXZ_TOOL_SYMLINKS=OFF -DXZ_DOXYGEN=OFF -DXZ_NLS=OFF
  cmake --build "xz-build/$abi" -j"$(nproc)"
  cmake --install "xz-build/$abi"
  mkdir -p "$OUT/$abi"
  "$BIN/${triple}${API}-clang" -c -O2 -fPIC -o "xz-build/$abi/qsort_r_shim.o" scripts/qsort_r_shim.c
  "$BIN/llvm-ar" rcs "xz-build/$abi/libqsortr.a" "xz-build/$abi/qsort_r_shim.o"
  (
    cd payload-src
    GOOS=android GOARCH=$goarch CGO_ENABLED=1 \
    CC="$BIN/${triple}${API}-clang" CXX="$BIN/${triple}${API}-clang++" \
    CGO_CFLAGS="-I$prefix/include -O2" CGO_LDFLAGS="-L$prefix/lib -L$ROOT/xz-build/$abi -lqsortr" \
    PKG_CONFIG_PATH="$prefix/lib/pkgconfig" \
    go build -trimpath -buildmode=pie -ldflags "-s -w -extldflags=-Wl,-z,max-page-size=16384" -o "$OUT/$abi/libpayload.so" .
  )
  ls -l "$OUT/$abi/libpayload.so"
  "$BIN/llvm-readelf" -lW "$OUT/$abi/libpayload.so" | grep -E "LOAD|INTERP" || true
}

build arm64-v8a aarch64-linux-android arm64
build x86_64 x86_64-linux-android amd64
