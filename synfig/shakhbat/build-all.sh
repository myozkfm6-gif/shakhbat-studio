#!/usr/bin/env bash
# Build synfig-core, its modules and the Shakhbat JNI bridge for every ABI and
# collect stripped libraries into <out>/<abi>. Work trees are kept in <work> so
# later builds only redo what changed.
# usage: build-all.sh <work> <out> <abi>...
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd)
WORK=$1; OUT=$2; shift 2
NDK=${ANDROID_NDK_HOME:?}
BIN=$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin
bash "$HERE/fetch-sources.sh" "$WORK/src"
python3 "$HERE/prepare.py" "$HERE/../upstream" "$WORK"
for ABI in "$@"; do
  bash "$HERE/build-deps.sh" "$ABI" "$WORK/src/x" "$WORK"
  # glib is linked in through pkg-config flags, which ninja does not track:
  # drop a libsynfig.so older than the glib archive so it is linked again
  L="$WORK/$ABI/build/synfig/output/lib/libsynfig.so"
  if [ -f "$L" ] && [ "$WORK/$ABI/prefix/lib/libglib-2.0.a" -nt "$L" ]; then rm -f "$L"; fi
  # rebuild the core whenever the prepared sources or the bridge changed
  rm -f "$WORK/$ABI/build/synfig/build.ninja"
  bash "$HERE/build-core.sh" "$ABI" "$WORK" "$WORK/synfig-src" "$HERE/wrap"
  case $ABI in arm64-v8a) T=aarch64-linux-android;; x86_64) T=x86_64-linux-android;; armeabi-v7a) T=arm-linux-androideabi;; esac
  O=$WORK/$ABI/build/synfig/output
  mkdir -p "$OUT/$ABI"; rm -f "$OUT/$ABI"/*.so
  for f in "$O"/lib/libsynfig.so "$O"/lib/libshakhbat_synfig.so "$O"/lib/synfig/modules/*.so; do
    "$BIN/llvm-strip" --strip-unneeded -o "$OUT/$ABI/$(basename "$f")" "$f"
  done
  cp "$BIN/../sysroot/usr/lib/$T/libc++_shared.so" "$OUT/$ABI/"
  # the command line renderer, for device tests (not packaged)
  mkdir -p "$WORK/cli/$ABI"; "$BIN/llvm-strip" -o "$WORK/cli/$ABI/synfig" "$O/bin/synfig"
  # keep only what later builds reuse
  find "$WORK/$ABI/build" -mindepth 1 -maxdepth 1 -type d ! -name synfig -exec rm -rf {} +
done
echo "synfig libraries in $OUT"
