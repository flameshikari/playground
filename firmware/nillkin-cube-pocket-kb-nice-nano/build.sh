#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
git submodule update --init vendor/remapper vendor/nrf
work="$PWD/build"
mkdir -p "$work"
# Extract clean sources for each build. Keep west downloads outside the patched trees.
stage=$(mktemp -d "$work/stage.XXXXXXXX")
trap 'rm -rf -- "$stage"' EXIT
for name in nrf remapper; do
    mkdir "$stage/$name"
    git -C "vendor/$name" archive HEAD | tar -xf - -C "$stage/$name"
done
patches=$PWD/firmware/patches
patch --batch -s -d "$stage/nrf" -p1 < "$patches/nrf-fix.patch"
patch --batch -s -d "$stage/remapper" -p1 < "$patches/remapper-link.patch"
cp firmware/src/*.h "$stage/remapper/firmware-bluetooth/src/"
cp firmware/west.yml "$stage/nrf/west.yml"
if [[ ${1:-} == --check ]]; then exit 0; fi
cd "$work"
for name in nrf remapper; do
    if [[ -d "$name" ]]; then mv "$name" "$stage/$name.previous"; fi
    mv "$stage/$name" .
done
if [[ ! -d .west ]]; then west init -l nrf; fi
if [[ ${OFFLINE:-0} != 1 ]]; then west update --narrow --fetch-opt=--depth=1; fi
export ZEPHYR_BASE=$PWD/zephyr
app=$PWD/remapper/firmware-bluetooth
west build -p always -d out -b nice_nano "$app" -- -DBOARD_ROOT="$app"
cp out/firmware-bluetooth/zephyr/remapper.uf2 blkeyboard_link.uf2
