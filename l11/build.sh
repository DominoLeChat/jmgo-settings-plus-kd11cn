#!/usr/bin/env bash
# Build Settings+ L11 from the ORIGINAL settings app of your own projector (stock 8.1.1158, firmware 1.1.52.6).
#   l11/build.sh --stock original-settings.apk --inputs l11-inputs-dir [--out DIR]
#                [--keystore F --ks-alias A --ks-pass SPEC] [--repo owner/name] [--no-updater] [--skip-checks]
# Steps: decode the stock app -> apply the delta (layer 2) -> checkpoint 1 -> apply our patches (layer 3, apply.sh)
#        -> checkpoint 2 and 3 (the result is identical, entry by entry, to the tested L11) -> optional layer 4
#        (in-app updater + settings backup, own code) -> sign.
# Any deviation from the expected hashes stops the build. The key is yours (see apply.sh) unless you pass --keystore.
set -euo pipefail
R="$(cd "$(dirname "$0")/.." && pwd)"; H="$R/l11"
. "$R/tools/jdk17.sh"; pin_jdk17
STOCK_SHA256=47ccbf02ca7f748c5b58c4da077cdd98eb33b021eeb21669007102708f8f4cc6
STOCK="" IN="" OUT="$R/out/l11" KS="" KSA=settingsplus KSP="" REPO="" UPDATER=1 CHECKS=1
while [ $# -gt 0 ]; do case "$1" in
  --stock) STOCK="$2"; shift 2;; --inputs) IN="$2"; shift 2;; --out) OUT="$2"; shift 2;;
  --keystore) KS="$2"; shift 2;; --ks-alias) KSA="$2"; shift 2;; --ks-pass) KSP="$2"; shift 2;; --repo) REPO="$2"; shift 2;;
  --no-updater) UPDATER=0; shift;; --skip-checks) CHECKS=0; shift;; *) echo "unknown option $1" >&2; exit 2;; esac; done
[ -f "$STOCK" ] && [ -d "$IN/layer2" ] || { echo "usage: l11/build.sh --stock APK --inputs DIR (see header)" >&2; exit 2; }
GOT=$(sha256sum "$STOCK" | cut -d' ' -f1)
[ "$GOT" = "$STOCK_SHA256" ] || { echo "The original settings app is not the supported version (SHA-256 $GOT, expected $STOCK_SHA256). Supported: stock 8.1.1158, firmware 1.1.52.6." >&2; exit 1; }
[ -f "$R/tools/apktool_3.0.3.jar" ] || { echo "run ./setup.sh first" >&2; exit 1; }
abs(){ case "$1" in /*) printf %s "$1";; *) printf %s "$PWD/$1";; esac; }
OUT="$(abs "$OUT")"; IN="$(abs "$IN")"; STOCK="$(abs "$STOCK")"; [ -z "$KS" ] || KS="$(abs "$KS")"
mkdir -p "$OUT/tmp"; AT="java -Dfile.encoding=UTF-8 -Djava.io.tmpdir=$OUT/tmp -jar $R/tools/apktool_3.0.3.jar"; L2="$OUT/layer2_tree"; rm -rf "$L2"
echo "[1/5] decode the original settings app"
# apktool records the file name in apktool.yml, which the delta expects: decode a copy under the original name
mkdir -p "$OUT/stock"; cp "$STOCK" "$OUT/stock/JmGOSetting_OS8.0.apk"
$AT d -f --frame-path "$IN/frameworks" -o "$L2" "$OUT/stock/JmGOSetting_OS8.0.apk" >"$OUT/decode.log" 2>&1; rm -rf "$L2/build" "$L2/original"
echo "[2/5] apply the delta: delete $(wc -l < "$IN/layer2/delete.txt") files, patch, copy added files"
while read -r f; do [ -n "$f" ] && rm -f "$L2/$f"; done < "$IN/layer2/delete.txt"
( cd "$L2" && GIT_CEILING_DIRECTORIES="$OUT" git apply --unidiff-zero -p1 "$IN/layer2/modify.patch" )
cp -a "$IN/layer2/files/." "$L2/"
chk(){ # name expected-gz actual-dir
  "$H/hashtree.sh" "$3" | diff <(zcat "$2") - >"$OUT/$1.diff" || { echo "  FAIL ($1): see $OUT/$1.diff" >&2; head "$OUT/$1.diff" >&2; exit 1; }; }
if [ "$CHECKS" = 1 ]; then chk cp1 "$IN/checkpoints/layer2_output_tree.sha256.gz" "$L2"; echo "  checkpoint 1 OK"; fi
echo "[3/5] apply our patches (layer 3) and build the 1:1 L11"
"$R/apply.sh" --from-tree "$L2" --overlay "$IN/overlay" --frameworks "$IN/frameworks" --out "$OUT/l3" >"$OUT/l3.log" 2>&1 || { tail -20 "$OUT/l3.log" >&2; exit 1; }
if [ "$CHECKS" = 1 ]; then
  chk cp2 "$IN/checkpoints/L11_tree.sha256.gz" "$OUT/l3/tree"; echo "  checkpoint 2 OK (source tree identical to L11)"
  python3 -I "$H/compare_apk.py" "$OUT"/l3/JMGO_SettingsPlus_3862.apk <(zcat "$IN/checkpoints/L11_apk_entries.sha256.gz") >"$OUT/cp3.diff" \
    || { echo "  FAIL (cp3): see $OUT/cp3.diff" >&2; head "$OUT/cp3.diff" >&2; exit 1; }
  echo "  checkpoint 3 OK ($(head -1 "$OUT/cp3.diff"))"; echo "RESULT: 1:1 reproduction of L11 confirmed"
fi
if [ "$UPDATER" = 0 ] && [ -z "$KS" ]; then cp "$OUT"/l3/JMGO_SettingsPlus_3862.apk "$OUT/SettingsPlus-L11.apk"; echo "APK: $OUT/SettingsPlus-L11.apk"; exit 0; fi
read -r VN VC < "$H/VERSION"
echo "[4/5] add the in-app updater and settings backup (layer 4), version $VN ($VC)"
ARGS=(--from-tree "$L2" --overlay "$IN/overlay" --frameworks "$IN/frameworks" --out "$OUT/l4" --version-code "$VC" --version-name "$VN")
[ "$UPDATER" = 1 ] && ARGS+=(--update-module "$R/modules/update" --update-repo "$REPO" --channel-prefix l11-)
[ -n "$KS" ] && ARGS+=(--keystore "$KS" --ks-alias "$KSA" --ks-pass "$KSP")
"$R/apply.sh" "${ARGS[@]}" >"$OUT/l4.log" 2>&1 || { tail -20 "$OUT/l4.log" >&2; exit 1; }
echo "[5/5] signed"; cp "$OUT/l4/JMGO_SettingsPlus_${VC}.apk" "$OUT/SettingsPlus-L11-$VN.apk"; grep -E "certificate SHA-256" "$OUT/l4.log" || true
echo "APK: $OUT/SettingsPlus-L11-$VN.apk"
