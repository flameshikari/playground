#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
git submodule update --init vendor/openrgb
if [[ ${1:-} == --check ]]; then
    git -C vendor/openrgb apply --check ../../local.patch
    exit 0
fi
if [[ -e src || -L src ]]; then
    echo 'src already exists. Save your changes and move it aside before preparing again.' >&2
    exit 1
fi
work=$(mktemp -d .prepare.XXXXXXXX)
trap 'rm -rf -- "$work"' EXIT
git clone --quiet --no-hardlinks --no-checkout vendor/openrgb "$work"
git -C "$work" checkout -q --detach "$(git -C vendor/openrgb rev-parse HEAD)"
git -C "$work" apply ../local.patch
mv -T "$work" src
