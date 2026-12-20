#!/usr/bin/env bash
# Cross-compile synfig-core and its dependency chain for one Android ABI.
# usage: build.sh <abi> <src-dir> <work-dir>
set -euo pipefail
ABI=$1; SRC=$2; WORK=$3
API=28
NDK=${ANDROID_NDK_HOME:?}
TC=$NDK/toolchains/llvm/prebuilt/linux-x86_64
case $ABI in
  arm64-v8a) TRIPLE=aarch64-linux-android; CPU=aarch64; FAM=aarch64;;
  x86_64) TRIPLE=x86_64-linux-android; CPU=x86_64; FAM=x86_64;;
  armeabi-v7a) TRIPLE=armv7a-linux-androideabi; CPU=armv7; FAM=arm;;
  *) echo "bad abi"; exit 2;;
esac
P=$WORK/$ABI/prefix; B=$WORK/$ABI/build; mkdir -p $P $B
export CC="$TC/bin/${TRIPLE}${API}-clang" CXX="$TC/bin/${TRIPLE}${API}-clang++"
export AR=$TC/bin/llvm-ar RANLIB=$TC/bin/llvm-ranlib STRIP=$TC/bin/llvm-strip NM=$TC/bin/llvm-nm
export CFLAGS="-fPIC -O2" CXXFLAGS="-fPIC -O2" CPPFLAGS="-I$P/include" LDFLAGS="-L$P/lib"
export PKG_CONFIG_LIBDIR=$P/lib/pkgconfig:$P/share/pkgconfig PKG_CONFIG_PATH= PKG_CONFIG_SYSROOT_DIR=
J=$(nproc)
CROSS=$WORK/$ABI/cross.ini
cat > $CROSS <<EOF
[binaries]
c = '$CC'
cpp = '$CXX'
ar = '$AR'
strip = '$STRIP'
pkg-config = 'pkg-config'
[built-in options]
c_args = ['-fPIC','-I$P/include']
cpp_args = ['-fPIC','-I$P/include']
c_link_args = ['-L$P/lib']
cpp_link_args = ['-L$P/lib']
[properties]
needs_exe_wrapper = true
[host_machine]
system = 'android'
cpu_family = '$FAM'
cpu = '$CPU'
endian = 'little'
EOF
done_mark() { touch $B/.done-$1; }
is_done() { [ -f $B/.done-$1 ]; }
meson_build() { # name srcdir opts...
  local n=$1 s=$2; shift 2
  is_done $n && return 0
  echo "== $n"
  rm -rf $B/$n
  meson setup $B/$n $s --cross-file $CROSS --prefix $P --libdir lib --default-library static --buildtype release -Dwrap_mode=nodownload "$@" > $B/$n.log 2>&1 || { tail -40 $B/$n.log; exit 1; }
  ninja -C $B/$n -j$J install >> $B/$n.log 2>&1 || { tail -60 $B/$n.log; exit 1; }
  done_mark $n
}
cmake_build() {
  local n=$1 s=$2; shift 2
  is_done $n && return 0
  echo "== $n"
  rm -rf $B/$n
  cmake -S $s -B $B/$n -G Ninja -DCMAKE_TOOLCHAIN_FILE=$NDK/build/cmake/android.toolchain.cmake -DANDROID_ABI=$ABI -DANDROID_PLATFORM=android-$API \
    -DCMAKE_INSTALL_PREFIX=$P -DCMAKE_INSTALL_LIBDIR=lib -DCMAKE_PREFIX_PATH=$P -DCMAKE_FIND_ROOT_PATH=$P -DBUILD_SHARED_LIBS=OFF -DCMAKE_POSITION_INDEPENDENT_CODE=ON -DCMAKE_BUILD_TYPE=Release -DCMAKE_POLICY_VERSION_MINIMUM=3.5 "$@" > $B/$n.log 2>&1 || { tail -40 $B/$n.log; exit 1; }
  ninja -C $B/$n -j$J install >> $B/$n.log 2>&1 || { tail -60 $B/$n.log; exit 1; }
  done_mark $n
}
auto_build() {
  local n=$1 s=$2; shift 2
  is_done $n && return 0
  echo "== $n"
  rm -rf $B/$n; mkdir -p $B/$n
  (cd $B/$n && $s/configure --host=$TRIPLE --prefix=$P --libdir=$P/lib --enable-static --disable-shared --with-pic "$@") > $B/$n.log 2>&1 || { tail -40 $B/$n.log; exit 1; }
  make -C $B/$n -j$J install >> $B/$n.log 2>&1 || { tail -60 $B/$n.log; exit 1; }
  done_mark $n
}
X=$SRC
mkdir -p $P/lib/pkgconfig
printf 'Name: zlib\nDescription: zlib from the NDK sysroot\nVersion: 1.3.0\nLibs: -lz\nCflags:\n' > $P/lib/pkgconfig/zlib.pc
auto_build libffi $X/libffi-3.8.3 --disable-docs --disable-multi-os-directory
cmake_build pcre2 $X/pcre2-10.49 -DPCRE2_BUILD_TESTS=OFF -DPCRE2_BUILD_PCRE2GREP=OFF -DPCRE2_SUPPORT_JIT=OFF
meson_build intl $X/proxy-libintl
# glib is linked statically into libsynfig.so. There, C++ static constructors
# can run before glib's own constructor and take quarks too early; g_quark_init
# then aborts ("quark_seq_id == 0") and the app crashes in the Synfig room.
# Give the original glib and gobject constructors init priorities so they run
# first (glib 101, then gobject 102). Same functions, only the order changes.
sed -i 's/^G_DEFINE_CONSTRUCTOR(glib_init_ctor)$/static void __attribute__((constructor(101))) glib_init_ctor (void);/' $X/glib-2.90.2/glib/glib-init.c
sed -i 's/^G_DEFINE_CONSTRUCTOR (gobject_init_ctor)$/static void __attribute__((constructor(102))) gobject_init_ctor (void);/' $X/glib-2.90.2/gobject/gtype.c
grep -q 'constructor(101))) glib_init_ctor' $X/glib-2.90.2/glib/glib-init.c && grep -q 'constructor(102))) gobject_init_ctor' $X/glib-2.90.2/gobject/gtype.c || { echo "glib constructor-order patch did not apply"; exit 1; }
# "glib-ordered" (not "glib"): an older cache holds .done-glib from before the patch above
meson_build glib-ordered $X/glib-2.90.2 -Dtests=false -Dintrospection=disabled -Dnls=disabled -Dselinux=disabled -Dxattr=false -Dlibmount=disabled -Dman-pages=disabled -Ddocumentation=false -Dsysprof=disabled -Dlibelf=disabled -Dglib_debug=disabled
meson_build sigc $X/libsigc++-2.12.1 -Dmaintainer-mode=true -Dbuild-examples=false -Dbuild-tests=false -Dbuild-documentation=false -Dvalidation=false
meson_build glibmm $X/glibmm-2.66.10 -Dmaintainer-mode=true -Dbuild-examples=false -Dbuild-documentation=false
cmake_build libxml2 $X/libxml2-2.15.4 -DLIBXML2_WITH_PYTHON=OFF -DLIBXML2_WITH_ICONV=ON -DLIBXML2_WITH_LZMA=OFF -DLIBXML2_WITH_ZLIB=ON -DLIBXML2_WITH_TESTS=OFF -DLIBXML2_WITH_PROGRAMS=OFF -DLIBXML2_WITH_ICU=OFF
meson_build xmlpp $X/libxml++-2.42.3 -Dmaintainer-mode=true -Dbuild-examples=false -Dbuild-documentation=false -Dbuild-tests=false -Dvalidation=false
cmake_build fftw $X/fftw-3.3.11 -DBUILD_TESTS=OFF -DENABLE_THREADS=OFF -DDISABLE_FORTRAN=ON
cmake_build png $X/libpng-1.6.59 -DPNG_SHARED=OFF -DPNG_TESTS=OFF -DPNG_TOOLS=OFF
cmake_build jpeg $X/libjpeg-turbo-3.1.3 -DENABLE_SHARED=OFF -DWITH_TURBOJPEG=OFF
meson_build freetype $X/freetype-2.15.0 -Dharfbuzz=disabled -Dbrotli=disabled -Dbzip2=disabled -Dpng=enabled -Dzlib=system
meson_build fribidi $X/fribidi-1.0.16 -Ddocs=false -Dbin=false -Dtests=false
meson_build harfbuzz $X/harfbuzz-14.4.0 -Dtests=disabled -Ddocs=disabled -Dutilities=disabled -Dicu=disabled -Dglib=disabled -Dgobject=disabled -Dcairo=disabled -Dfreetype=enabled -Dintrospection=disabled -Dbenchmark=disabled
auto_build ltdl $X/libtool-2.6.2 --enable-ltdl-install
cmake_build imath $X/Imath-3.2.3 -DBUILD_TESTING=OFF -DPYTHON=OFF
cmake_build openexr $X/openexr-3.4.16 -DBUILD_TESTING=OFF -DOPENEXR_BUILD_TOOLS=OFF -DOPENEXR_INSTALL_EXAMPLES=OFF -DOPENEXR_BUILD_EXAMPLES=OFF -DOPENEXR_FORCE_INTERNAL_DEFLATE=ON -DOPENEXR_BUILD_PYTHON=OFF -DOPENEXR_INSTALL_DOCS=OFF
echo "deps ok for $ABI"
