#!/usr/bin/env bash
# Maintainer tool: pack the inputs of the L11 build from the private workbench into one archive.
#   l11/make-inputs.sh <workbench dir> <out dir>      -> <out>/l11-inputs.tar.xz (+ .sha256)
# Contents: layer2/ (community-mod delta against the stock settings app), overlay/ (iris/aperture files),
# frameworks/ (device framework-res for apktool), checkpoints/ (hash lists proving the 1:1 result).
set -euo pipefail
W="${1:?workbench dir}"; O="${2:?out dir}"; mkdir -p "$O"; S="$(mktemp -d)"; trap 'rm -rf "$S"' EXIT
mkdir -p "$S/l11-inputs"; cp -a "$W/layer2" "$W/checkpoints" "$S/l11-inputs/"
cp -a "$W/inputs/overlay" "$W/inputs/frameworks" "$S/l11-inputs/"
tar -C "$S" -cf - l11-inputs | xz -9e -T0 > "$O/l11-inputs.tar.xz"
( cd "$O" && sha256sum l11-inputs.tar.xz > l11-inputs.tar.xz.sha256 ); ls -l "$O"
