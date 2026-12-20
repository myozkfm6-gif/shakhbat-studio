#!/usr/bin/env bash
# يصدّر دمى .p2lrt الجاهزة لغرفة PSD2Live بأداة PSD2Live نفسها (بدون واجهة) من ملفات PSD أمثلته (CC0).
# يحتاج JDK 25. الناتج: app/src/main/assets/psd2live/rigs/<name>.p2lrt
set -euo pipefail
root="$(cd "$(dirname "$0")/../.." && pwd)"
java="${JAVA25:-java}"
work="${TMPDIR:-/tmp}/psd2live-headless"
rm -rf "$work"; mkdir -p "$work"
cp -r "$root/psd2live/upstream/." "$work/"
(cd "$work" && ./gradlew --no-daemon -q headlessFatJar -Ppsd2live.cubismHost=false)
jar="$work/build/distributions/PSD2Live-$(grep '^version' "$work/build.gradle.kts" | cut -d'"' -f2)-headless.jar"
out="$root/app/src/main/assets/psd2live/rigs"; mkdir -p "$out"
for n in tml ds; do
  "$java" -Djava.awt.headless=true -jar "$jar" export "$root/app/src/main/assets/characters/psd2live/$n/$n.psd" --target p2lrt --set compress=true --output "$work/out/$n"
  cp "$work/out/$n/$n.p2lrt" "$out/"
done
ls -l "$out"
