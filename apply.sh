#!/usr/bin/env bash
# Build JMGO Settings+ (KD11CN) from YOUR copy of the base APK. Nothing proprietary is shipped in this repo.
#
#   ./apply.sh --base /path/JMGO_SettingsPlus_EN.apk [--overlay DIR] [--frameworks DIR]
#              [--out DIR] [--version-code N] [--version-name S] [--tree-only] [--no-java]
#
#  --from-tree   (private workbench) start from an already prepared decoded tree instead of --base
#  --base        the base APK you supply; its SHA-256 is checked (see BASE_SHA256 below)
#  --overlay     optional private directory with files ported from the vendor app (see docs/BUILD.md);
#                without it the iris/aperture feature set is NOT built and the result is untested
#  --frameworks  directory holding the device framework-res as apktool "1.apk" (optional, passed to --frame-path)
#  --tree-only   stop after patching the decoded tree (used to verify reproducibility)
#  The signing key is generated on first run in ./keys (random password, git-ignored). It is YOUR key.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"; T="$ROOT/tools"
. "$T/jdk17.sh"; pin_jdk17   # JDK 17 only (JDK 19+ changes the decoded tree, JDK 21 javac breaks d8 8.0.40)
BASE_SHA256=b1140a1b4cbf7961da6673a89a8f3ce59994006da9ffb206ee9582566aa499d7
BASE="" FROM_TREE="" OVERLAY="" FW="" OUT="$ROOT/out" VC=3862 VN="JMGO Settings+ L11" TREE_ONLY=0 JAVA=1
while [ $# -gt 0 ]; do case "$1" in
  --base) BASE="$2"; shift 2;; --from-tree) FROM_TREE="$2"; shift 2;; --overlay) OVERLAY="$2"; shift 2;; --frameworks) FW="$2"; shift 2;;
  --out) OUT="$2"; shift 2;; --version-code) VC="$2"; shift 2;; --version-name) VN="$2"; shift 2;;
  --tree-only) TREE_ONLY=1; shift;; --no-java) JAVA=0; shift;; *) echo "unknown option $1" >&2; exit 2;; esac; done
if [ -z "$FROM_TREE" ]; then
  [ -f "$BASE" ] || { echo "--base APK required" >&2; exit 2; }
  GOT=$(sha256sum "$BASE" | cut -d' ' -f1)
  [ "$GOT" = "$BASE_SHA256" ] || { echo "Base APK SHA-256 mismatch: got $GOT, expected $BASE_SHA256" >&2; exit 1; }
fi
AT="java -Dfile.encoding=UTF-8 -Djava.io.tmpdir=$OUT/tmp -jar $T/apktool_3.0.3.jar"; mkdir -p "$OUT/tmp"
FWARG=(); [ -n "$FW" ] && FWARG=(--frame-path "$FW")
TREE="$OUT/tree"; rm -rf "$TREE"
if [ -n "$FROM_TREE" ]; then echo "[1/8] using prepared tree $FROM_TREE (private layer-2 output)"; mkdir -p "$TREE"; cp -a "$FROM_TREE/." "$TREE/"
else echo "[1/8] decode base"; $AT d -f "${FWARG[@]}" -o "$TREE" "$BASE" >"$OUT/decode.log" 2>&1; fi
rm -rf "$TREE/build" "$TREE/original"
echo "[2/8] remove classes/resources listed in patches/deleted-files.txt"
while read -r f; do [ -n "$f" ] && rm -f "$TREE/$f"; done < "$ROOT/patches/deleted-files.txt"
echo "[3/8] English resources step"; python3 -I "$ROOT/scripts/step_english.py" "$TREE" | tail -3
echo "[4/8] add own classes/resources"; cp -r "$ROOT/smali-added/." "$TREE/"
echo "[5/8] apply patches (git apply --unidiff-zero, exact base => exact line numbers)"
export GIT_CEILING_DIRECTORIES="$OUT"
for p in $(find "$ROOT/patches" -name '*.diff' | sort); do
  (cd "$TREE" && git apply --unidiff-zero -p1 "$p") || { echo "patch failed: $p" >&2; exit 1; }
done
if [ -n "$OVERLAY" ]; then echo "[5b] private overlay: $OVERLAY"; cp -r "$OVERLAY/." "$TREE/"
else echo "WARNING: no --overlay: the vendor-derived iris/aperture files are missing; build is partial and UNVERIFIED" >&2; fi
sed -i "s/^  versionCode: .*/  versionCode: $VC/; s/^  versionName: .*/  versionName: $VN/" "$TREE/apktool.yml"
[ "$TREE_ONLY" = 1 ] && { echo "tree ready: $TREE"; exit 0; }
echo "[6/8] Java -> dex"
if [ "$JAVA" = 1 ]; then "$T/build_java.sh" "$OUT/java"; fi
echo "[7/8] apktool build, add MQTT dex, align"
rm -f "$OUT/unsigned.apk" "$OUT/aligned.apk"
$AT b "${FWARG[@]}" -o "$OUT/unsigned.apk" "$TREE" >"$OUT/build.log" 2>&1 || { tail -20 "$OUT/build.log"; exit 1; }
if [ "$JAVA" = 1 ]; then
  N=$(unzip -l "$OUT/unsigned.apk" | grep -cE ' classes[0-9]*\.dex$'); NEXT=$((N+1))
  rm -rf "$OUT/pk"; mkdir -p "$OUT/pk"; cp "$OUT/java/dex/classes.dex" "$OUT/pk/classes$NEXT.dex"
  (cd "$OUT/pk" && zip -q -0 "$OUT/unsigned.apk" "classes$NEXT.dex")
fi
zipalign -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
echo "[8/8] sign with your own key"
mkdir -p "$ROOT/keys"; KS="$ROOT/keys/settingsplus.jks"; PW="$ROOT/keys/password.txt"
if [ ! -f "$KS" ]; then
  umask 077; openssl rand -base64 24 | tr -d '=+/' > "$PW"
  keytool -genkeypair -keystore "$KS" -storepass "$(cat "$PW")" -keypass "$(cat "$PW")" -alias settingsplus \
    -keyalg RSA -keysize 4096 -validity 9125 -dname "CN=Settings Plus personal build" >/dev/null
  echo "NEW KEY created in $KS (back it up; losing it means uninstall/reinstall for every update)"
fi
APK="$OUT/JMGO_SettingsPlus_${VC}.apk"
apksigner sign --ks "$KS" --ks-pass "pass:$(cat "$PW")" --key-pass "pass:$(cat "$PW")" --out "$APK" "$OUT/aligned.apk"
apksigner verify -v --print-certs "$APK" | grep -E "^Verifies|v[123] scheme|certificate SHA-256"
sha256sum "$APK"
