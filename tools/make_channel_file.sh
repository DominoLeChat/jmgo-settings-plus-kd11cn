#!/usr/bin/env bash
# Writes the channel file (stable.properties or alpha.properties) that the in-app updater and settingsplus.sh read.
#   scripts/make_channel_file.sh <signed.apk> <tag> <stable|alpha> [--out DIR] [--notes URL]
# The APK must be attached under the same name to the GitHub release <tag>. Needs aapt (or aapt2) and apksigner.
set -euo pipefail
APK="${1:?usage: $0 <signed.apk> <tag> <stable|alpha> [--out DIR] [--notes URL]}"; TAG="${2:?tag}"; CH="${3:?channel}"; shift 3
OUT="$(dirname "$APK")" NOTES="" MINFW=1.1.52.6 MODEL=KD11CN
while [ $# -gt 0 ]; do case "$1" in --out) OUT="$2"; shift 2;; --notes) NOTES="$2"; shift 2;; *) echo "unknown option $1" >&2; exit 2;; esac; done
die(){ echo "ERROR: $*" >&2; exit 1; }
[[ "$CH" =~ ^(stable|alpha)$ ]] || die "channel must be stable or alpha"
[[ "$TAG" =~ ^v[0-9][A-Za-z0-9._+-]{0,40}$ ]] || die "bad tag '$TAG'"
NAME=$(basename "$APK"); [[ "$NAME" =~ ^[A-Za-z0-9][A-Za-z0-9._+-]{0,120}\.apk$ ]] || die "bad APK file name '$NAME'"
apksigner verify "$APK" >/dev/null || die "APK signature does not verify"
if command -v aapt >/dev/null; then B=$(aapt dump badging "$APK" | head -1); else B=$(aapt2 dump badging "$APK" | head -1); fi
PKG=$(sed -nE "s/^package: name='([^']+)'.*/\1/p" <<<"$B"); VC=$(sed -nE "s/.* versionCode='([0-9]+)'.*/\1/p" <<<"$B"); VN=$(sed -nE "s/.* versionName='([^']+)'.*/\1/p" <<<"$B")
[[ "$PKG" =~ ^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+$ ]] || die "package '$PKG' read from the APK is not a valid package name"
[[ "$VN" =~ ^[A-Za-z0-9._+-]{1,40}$ ]] || die "versionName '$VN' is not accepted by the updater"
[ "v$VN" = "$TAG" ] || die "tag $TAG does not match the APK's versionName $VN (expected v$VN)"
SIGNER=$(apksigner verify --print-certs "$APK" | grep -m1 "SHA-256 digest" | awk '{print $NF}')
mkdir -p "$OUT"
{ echo "format=1"; echo "channel=$CH"; echo "package=$PKG"; echo "versionCode=$VC"; echo "versionName=$VN"; echo "tag=$TAG"; echo "apk=$NAME"
  echo "size=$(wc -c < "$APK" | tr -d ' ')"; echo "sha256=$(sha256sum "$APK" | cut -d' ' -f1)"; echo "signerSha256=$SIGNER"
  echo "minFirmware=$MINFW"; echo "model=$MODEL"; if [ -n "$NOTES" ]; then echo "notes=$NOTES"; fi; } > "$OUT/$CH.properties"
cat "$OUT/$CH.properties"
