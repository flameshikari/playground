#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
case "${1:-firmware}" in
    firmware) exec ./firmware/build.sh ;;
    lodestone) exec ./lodestone/build.sh ;;
    all) ./firmware/build.sh && ./lodestone/build.sh ;;
    *) echo "Usage: $0 [firmware|lodestone|all]" >&2; exit 2 ;;
esac
