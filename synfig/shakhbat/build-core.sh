#!/usr/bin/env bash
# build synfig-core for one ABI against the prefix made by build.sh
set -euo pipefail
ABI=$1; WORK=$2; SRC=$3; WRAP=$4
P=$WORK/$ABI/prefix; NDK=${ANDROID_NDK_HOME:?}
export PKG_CONFIG_LIBDIR=$P/lib/pkgconfig:$P/share/pkgconfig PKG_CONFIG_PATH= PKG_CONFIG_SYSROOT_DIR=
O=$WORK/$ABI/build/synfig
[ -f $O/build.ninja ] || cmake -S $WRAP -B $O -G Ninja -DSYNFIG_SRC=$SRC -DCMAKE_TOOLCHAIN_FILE=$NDK/build/cmake/android.toolchain.cmake -DANDROID_ABI=$ABI -DANDROID_PLATFORM=android-28 -DANDROID_STL=c++_shared -DCMAKE_BUILD_TYPE=Release -DCMAKE_POLICY_VERSION_MINIMUM=3.5 -DCMAKE_PREFIX_PATH=$P -DCMAKE_FIND_ROOT_PATH=$P -DIntl_INCLUDE_DIR=$P/include -DIntl_LIBRARY=$P/lib/libintl.a -DCMAKE_CXX_FLAGS="-I$P/include" -DCMAKE_C_FLAGS="-I$P/include" -DCMAKE_SHARED_LINKER_FLAGS="-L$P/lib" -DCMAKE_MODULE_LINKER_FLAGS="-L$P/lib" -DCMAKE_EXE_LINKER_FLAGS="-L$P/lib" > $O.cfg.log 2>&1 || { tail -30 $O.cfg.log; exit 1; }
ninja -C $O -j$(nproc) -k 0 > $O.log 2>&1 || { grep -E "error:|FAILED|undefined" $O.log | sort -u | head -40; exit 1; }
echo "synfig ok for $ABI"
