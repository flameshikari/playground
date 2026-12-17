#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/../.."
root=$PWD
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

# Test the same patched source as Docker without modifying the QMK submodule.
radio=keyboards/keychron/common/wireless
mkdir -p "$work/$radio"
cp "vendor/qmk/$radio"/report_buffer.[ch] "$work/$radio/"
cd "$work"
git apply --include="$radio/report_buffer.*" "$root"/firmware/patches/*.patch
touch quantum.h report.h wireless.h lpm.h transport.h
"${CC:-cc}" -std=c11 -O2 -Wall -Wextra -Werror -I. -I"$radio" \
    "$root/firmware/tests/queue.c" -o test-queue
./test-queue
