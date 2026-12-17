#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
root=$PWD
cargo=${CARGO:-cargo}
host=$("$cargo" -vV | awk '/^host:/ {gsub(/\r/,"",$2);print $2}')
target=${LODESTONE_TARGET:-$host}
case "$target" in
    *-windows-msvc) os=windows; suffix=.exe ;;
    *-apple-darwin) os=darwin; suffix= ;;
    *-linux-gnu) os=linux; suffix= ;;
    *) echo "Unsupported desktop target: $target" >&2; exit 1 ;;
esac
case "$target" in
    x86_64-*) arch=amd64 ;;
    aarch64-*) arch=arm64 ;;
    *) echo "Unsupported CPU: $target" >&2; exit 1 ;;
esac
git submodule update --init vendor/lodestone
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
git -C vendor/lodestone archive HEAD | tar -x -C "$work"
cd "$work"
git apply "$root/lodestone/k2-he.patch"
bun install --frozen-lockfile
bun run check
bun test
bun run build
mkdir -p dist/licenses "$root/build"
cp LICENSE dist/licenses/Lodestone.txt
for family in geist geist-mono; do
    cp "node_modules/@fontsource-variable/$family/LICENSE" "dist/licenses/$family.txt"
done
cd src-tauri
"$cargo" build --release --locked --features custom-protocol --target "$target" --target-dir target
install -m 755 "target/$target/release/lodestone$suffix" "$root/build/lodestone-$os-$arch$suffix"
