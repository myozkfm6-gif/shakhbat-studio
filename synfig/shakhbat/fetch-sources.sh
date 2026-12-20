#!/usr/bin/env bash
# Download the source of every library synfig-core needs, pinned by sha256 or
# git commit, and unpack it into <dir>/x. Ubuntu's pool keeps the upstream
# release tarballs; two projects come straight from their git repositories.
# usage: fetch-sources.sh <dir>
set -euo pipefail
D=$1; mkdir -p "$D/x"; cd "$D"
POOL=http://archive.ubuntu.com/ubuntu/pool
while read -r sum path; do
  [ -z "$sum" ] && continue
  f=$(basename "$path")
  if ! echo "$sum  $f" | sha256sum -c --status >/dev/null 2>&1; then
    for i in 1 2 3 4 5 6; do
      curl -sf --max-time 600 -o "$f.part" "$POOL/$path" && mv "$f.part" "$f" && break
      echo "retry $f ($i)" >&2; sleep $((i * 5))
    done
    echo "$sum  $f" | sha256sum -c --quiet
  fi
done <<'EOF'
06eacd3a1ff757683b29985b2515e313a6aff09946f8ed56e07da77a2153943f main/libf/libffi/libffi_3.8.3.orig.tar.gz
929f0b20e62879252a15886b06c89f1edef61a363cbd5826fb041080a5e557ae main/p/pcre2/pcre2_10.49.orig.tar.gz
edf473b4f5ee70a31d2410622ee605dc4a2c8c46dbc0ec53c9abbaf3960232fd main/g/glib2.0/glib2.0_2.90.2.orig.tar.xz
e3a303ff4afc74b21ccdf27f1d1557af8450b00234036991e0c6d75597b186df main/libs/libsigc++-2.0/libsigc++-2.0_2.12.1.orig.tar.xz
ff04d4b56728bfd4a455065c85a10d7dc808145f6c2bc3b351d6c03ed5e6859f main/g/glibmm2.4/glibmm2.4_2.66.10.orig.tar.xz
5868d20db42ee21e4881bc53050c7fa226286a277cb3d0543f76b81f7571e934 main/libx/libxml2/libxml2_2.15.4+dfsg.orig.tar.xz
767b850854df80f73e2bedf9d5d1110237a488434ee08665e5f4d962a36d92c7 main/libx/libxml++2.6/libxml++2.6_2.42.3.orig.tar.xz
5630c24cdeb33b131612f7eb4b1a9934234754f9f388ff8617458d0be6f239a1 main/f/fftw3/fftw3_3.3.11.orig.tar.gz
2540302a1844ad2b2b501977abecfa850f265f97b78f065a712ab4074a89f5b5 main/libp/libpng1.6/libpng1.6_1.6.59.orig.tar.gz
3a13a5ba767dc8264bc40b185e41368a80d5d5f945944d1dbaa4b2fb0099f4e5 main/libj/libjpeg-turbo/libjpeg-turbo_3.1.3.orig.tar.gz
b4c815e73fc805b805a8def81252486c9d785aa2248bba26f967000e64d14573 main/f/freetype/freetype_2.15.0+dfsg.orig.tar.xz
1b1cde5b235d40479e91be2f0e88a309e3214c8ab470ec8a2744d82a5a9ea05c main/f/fribidi/fribidi_1.0.16.orig.tar.xz
3542659ee10c06c59e5de9209ba72d5453300a1c66b5afede2f21bc60ffc0735 main/h/harfbuzz/harfbuzz_14.4.0+ds.orig.tar.xz
24298b805b633bb8c5f25d0b6f7078c85039e690fc1990a273604e5136cf67b3 main/libt/libtool/libtool_2.6.2.orig.tar.xz
e10c12b3f21f45bf08e09d4215d9c7691368d747beebd840de0b6fefed2df9f8 universe/i/imath/imath_3.2.3.orig.tar.gz
EOF
if [ ! -f x/.unpacked ]; then
  rm -rf x; mkdir x
  for f in *.tar.*; do tar -xf "$f" -C x; done
  touch x/.unpacked
fi
gitpin() { # dir url commit
  [ -d "x/$1" ] && [ "$(git -C "x/$1" rev-parse HEAD)" = "$3" ] && return 0
  rm -rf "x/$1"; git init -q "x/$1"; git -C "x/$1" fetch -q --depth 1 "$2" "$3"; git -C "x/$1" checkout -q FETCH_HEAD
}
gitpin proxy-libintl https://github.com/frida/proxy-libintl 33934de09af6a6627eb44e310a8079df009abdbb
gitpin openexr-3.4.16 https://github.com/AcademySoftwareFoundation/openexr 37d012e2faa04dbf00ca169682ee1eb6d9e8603e
# libffi's release tarball in the pool is the git tree: generate its configure
[ -x x/libffi-3.8.3/configure ] || (cd x/libffi-3.8.3 && autoreconf -fi >/dev/null)
echo "sources ready in $D/x"
