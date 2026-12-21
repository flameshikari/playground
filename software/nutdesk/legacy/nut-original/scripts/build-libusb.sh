#!/usr/bin/env bash
set -euo pipefail
task_root=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
mkdir -p "$task_root/downloads"
archive="$task_root/downloads/libusb-1.0.28.tar.bz2"
if [[ ! -f "$archive" ]]; then
    curl -fL --retry 3 'https://github.com/libusb/libusb/releases/download/v1.0.28/libusb-1.0.28.tar.bz2' -o "$archive"
fi
build_dir="$task_root/downloads/libusb-hid-build"
mkdir -p "$build_dir"
tar -xjf "$archive" --strip-components=1 -C "$build_dir"
cd "$build_dir"
patch -p1 < "$task_root/src/libusb-windows-hid-report-length.patch"
./configure --host=x86_64-w64-mingw32 --disable-static --enable-shared
make -j4
cp libusb/.libs/libusb-1.0.dll "$task_root/downloads/libusb-1.0-hid-fixed.dll"
