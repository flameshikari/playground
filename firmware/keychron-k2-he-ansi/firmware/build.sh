#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
git submodule update --init vendor/qmk
git -C vendor/qmk submodule update --init --depth 1 lib/chibios lib/chibios-contrib lib/lufa lib/printf
docker buildx build --file firmware/Dockerfile --target firmware \
    --build-arg "JOBS=${JOBS:-8}" --output type=local,dest=build .
