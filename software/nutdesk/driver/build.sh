#!/usr/bin/env bash
set -euo pipefail
task_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
project_dir="$(dirname "$task_dir")"
cache="$project_dir/local/driver-cache"
mkdir -p "$cache" "$project_dir/build"
archive="$cache/nut-source-1a8369f86.tar.gz"
if [[ ! -f "$archive" ]]; then
    curl -fL 'https://api.github.com/repos/networkupstools/nut/tarball/1a8369f8688443a500527059167d2f66ca27535f' -o "$archive"
fi
printf '%s  %s\n' 'e09ffa22e1f0e1b0f53e972ac95cdfc14c19c579dad7a6bad36361ec59944439' "$archive" | sha256sum -c -
build_dir="$(mktemp -d "$project_dir/build/nut-driver.XXXXXXXX")"
tar -xzf "$archive" -C "$build_dir" --strip-components=1
cd "$build_dir"
patch -p1 < "$task_dir/fast-usb-read.patch"
./autogen.sh
mkdir -p "$build_dir/deps/lib/pkgconfig"
cp -r "$task_dir/include" "$build_dir/deps/"
x86_64-w64-mingw32-dlltool -d "$task_dir/libusb-1.0.def" -l "$build_dir/deps/lib/libusb-1.0.dll.a"
x86_64-w64-mingw32-dlltool -d "$task_dir/regex.def" -l "$build_dir/deps/lib/libregex.dll.a"
cat > "$build_dir/deps/lib/pkgconfig/libusb-1.0.pc" <<EOF
prefix=$build_dir/deps
libdir=\${prefix}/lib
includedir=\${prefix}/include
Name: libusb-1.0
Description: libusb Windows import library
Version: 1.0.28
Libs: -L\${libdir} -lusb-1.0
Cflags: -I\${includedir}
EOF
PKG_CONFIG_LIBDIR="$build_dir/deps/lib/pkgconfig" ./configure \
    --host=x86_64-w64-mingw32 --with-drivers=nutdrv_qx --with-usb=libusb-1.0 \
    --with-serial=no --with-ssl=no --with-snmp=no --with-neon=no --with-avahi=no \
    --with-ipmi=no --with-modbus=no --with-powerman=no --with-cgi=no --with-doc=no \
    --with-nut-scanner=no --with-dev=no --with-nutconf=no \
    --with-regex-includes="-I$build_dir/deps/include" \
    --with-regex-libs="-L$build_dir/deps/lib -lregex" --disable-shared --enable-static
make -C include -j4
make -C common -j4 CPPFLAGS="-I$build_dir/deps/include"
make -C drivers -j4 CPPFLAGS="-I$build_dir/deps/include" nutdrv_qx.exe
cp drivers/nutdrv_qx.exe "$project_dir/build/nutdrv_qx.rebuilt.exe"
printf 'Built: %s\nBuild directory: %s\n' "$project_dir/build/nutdrv_qx.rebuilt.exe" "$build_dir"
