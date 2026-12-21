#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
git submodule update --init vendor/nutdesk
if [[ ${1:-} == --check ]]; then
    git -C vendor/nutdesk apply --check ../../client.patch
    exit 0
fi
if [[ -e client || -L client ]]; then
    echo 'client already exists; save local changes before preparing again.' >&2
    exit 1
fi
work=$(mktemp -d .prepare.XXXXXXXX)
trap 'rm -rf -- "$work"' EXIT
git clone --quiet --no-hardlinks --no-checkout vendor/nutdesk "$work"
git -C "$work" checkout -q --detach "$(git -C vendor/nutdesk rev-parse HEAD)"
git -C "$work" apply ../client.patch
mv -T "$work" client
