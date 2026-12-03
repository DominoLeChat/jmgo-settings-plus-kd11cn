#!/usr/bin/env bash
# Writes update.properties for a release APK (attach BOTH files to the GitHub release).
#   scripts/make_update_manifest.sh <signed.apk> [--min-firmware 1.1.52.6] [--model KD11CN] [--notes https://...] [--out DIR]
# Reads package/versionCode/versionName with aapt and the signer with apksigner (both installed by setup.sh).
set -euo pipefail
APK="${1:?usage: $0 <signed.apk> [--min-firmware V] [--model M] [--notes URL] [--out DIR]}"; shift
MINFW=1.1.52.6 MODEL=KD11CN NOTES="" OUT="$(dirname "$APK")"
while [ $# -gt 0 ]; do case "$1" in --min-firmware) MINFW="$2"; shift 2;; --model) MODEL="$2"; shift 2;;
  --notes) NOTES="$2"; shift 2;; --out) OUT="$2"; shift 2;; *) echo "unknown option $1" >&2; exit 2;; esac; done
die(){ echo "ERROR: $*" >&2; exit 1; }
command -v aapt >/dev/null && command -v apksigner >/dev/null || die "aapt and apksigner are needed (./setup.sh)"
apksigner verify "$APK" >/dev/null || die "APK signature does not verify"
B=$(aapt dump badging "$APK" | head -1)   # package: name='…' versionCode='…' versionName='…'
PKG=$(sed -nE "s/.*name='([^']+)'.*/\1/p" <<<"$B"); VC=$(sed -nE "s/.*versionCode='([0-9]+)'.*/\1/p" <<<"$B"); VN=$(sed -nE "s/.*versionName='([^']+)'.*/\1/p" <<<"$B")
[ "$PKG" = com.jmgo.setting.clone ] || die "unexpected package '$PKG'"
[[ "$VN" =~ ^[A-Za-z0-9._+-]{1,40}$ ]] || die "versionName '$VN' has characters the updater refuses"
NAME="JMGO-SettingsPlus-$VN.apk"; [ "$(basename "$APK")" = "$NAME" ] || { cp "$APK" "$OUT/$NAME"; echo "copied as $OUT/$NAME (asset name the manifest points to)"; }
SIGNER=$(apksigner verify --print-certs "$APK" | grep -m1 "SHA-256 digest" | awk '{print $NF}')
{ echo "format=1"; echo "package=$PKG"; echo "versionCode=$VC"; echo "versionName=$VN"; echo "apk=$NAME"
  echo "size=$(wc -c < "$APK" | tr -d ' ')"; echo "sha256=$(sha256sum "$APK" | cut -d' ' -f1)"; echo "signerSha256=$SIGNER"
  echo "minFirmware=$MINFW"; echo "model=$MODEL"; if [ -n "$NOTES" ]; then echo "notes=$NOTES"; fi; } > "$OUT/update.properties"
cat "$OUT/update.properties"
echo "Attach $OUT/$NAME and $OUT/update.properties to the release. The release must be marked 'latest'."
