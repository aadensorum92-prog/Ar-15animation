#!/usr/bin/env bash
# Compiles a high-dynamic-range studio softbox .hdr/.exr environment into
# Filament-ready .ktx IBL + Skybox cubemaps using Google Filament's `cmgen`.
#
# Usage:
#   ./scripts/prepare_hdri.sh path/to/studio_softbox_4k.hdr
#
# Download `cmgen` from: https://github.com/google/filament/releases

set -euo pipefail

if [ $# -lt 1 ]; then
  echo "Usage: $0 <input.hdr|input.exr>"
  exit 1
fi

INPUT_HDR="$1"
OUT_DIR="app/src/main/assets/envs"
mkdir -p "$OUT_DIR"

cmgen \
  --format=ktx \
  --size=256 \
  --extract-blur=0.08 \
  --deploy="$OUT_DIR/studio_softbox" \
  "$INPUT_HDR"

echo "Done! Generated:"
echo "  $OUT_DIR/studio_softbox_ibl.ktx"
echo "  $OUT_DIR/studio_softbox_skybox.ktx"
