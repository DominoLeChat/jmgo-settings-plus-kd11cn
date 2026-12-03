#!/usr/bin/env bash
# Installer: ./install.sh <IP> [port] [--mod APK] [--workbench DIR] [--dry-run] [--yes] [--force-firmware]
#  1. adb connect  2. check model/firmware  3. pull the projector's ORIGINAL settings APK (identification only)
#  4. build (apply.sh, or the private workbench if --workbench)  5. check signature compatibility  6. install
# Nothing proprietary is downloaded or distributed: the original APK is pulled from YOUR device into ./out/stock/.
# --dry-run: only read-only adb commands (connect/getprop/pm path); no pull, no build, no install.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"; OUT="$ROOT/out"
EXPECT_MODEL=KD11CN; EXPECT_FW=1.1.52.6; STOCK_PKG=com.jmgo.setting.x; OUR_PKG=com.jmgo.setting.clone
STOCK_SHA256=47ccbf02ca7f748c5b58c4da077cdd98eb33b021eeb21669007102708f8f4cc6
IP="${1:-}"; [ -n "$IP" ] || { sed -n 2,7p "$0"; exit 2; }; shift; PORT=5555
[[ "${1:-}" =~ ^[0-9]+$ ]] && { PORT="$1"; shift; }
MOD="" WB="" DRY=0 YES=0 FORCEFW=0
while [ $# -gt 0 ]; do case "$1" in --mod) MOD="$2"; shift 2;; --workbench) WB="$2"; shift 2;; --dry-run) DRY=1; shift;; --yes) YES=1; shift;; --force-firmware) FORCEFW=1; shift;; *) echo "unknown option $1" >&2; exit 2;; esac; done
say(){ printf '\n== %s\n' "$*"; }; die(){ echo "ERROR: $*" >&2; exit 1; }
. "$ROOT/tools/jdk17.sh"   # JDK 17 is required to build (see README "Why JDK 17"); no fallback to another version
command -v adb >/dev/null || die "adb not found (install android-tools-adb / platform-tools)"
DEV="$IP:$PORT"; ADB=(adb -s "$DEV")
say "1/6 connect $DEV"; adb connect "$DEV" | tee /dev/stderr | grep -qiE "connected" || die "cannot connect (enable network debugging on the projector)"
say "2/6 check device"
MODEL=$("${ADB[@]}" shell getprop ro.product.model | tr -d '\r'); FW=$("${ADB[@]}" shell getprop ro.system_ext.build.version.incremental | tr -d '\r')
echo "model=$MODEL firmware=$FW"
[ "$MODEL" = "$EXPECT_MODEL" ] || die "model is '$MODEL', this project targets $EXPECT_MODEL only"
if [ "$FW" != "$EXPECT_FW" ]; then [ "$FORCEFW" = 1 ] || die "firmware '$FW' != $EXPECT_FW (supported). Use --force-firmware at your own risk"; echo "WARNING: unsupported firmware, forced"; fi
SP=$("${ADB[@]}" shell pm path "$STOCK_PKG" | tr -d '\r' | sed 's/^package://' | head -1); [ -n "$SP" ] || die "original package $STOCK_PKG not found"
echo "original APK on device: $SP"
INST=$("${ADB[@]}" shell pm path "$OUR_PKG" | tr -d '\r' | sed 's/^package://' | head -1 || true); echo "already installed Settings+: ${INST:-no}"
if [ "$DRY" = 1 ]; then say "DRY RUN — plan (nothing changed)"
  if J=$(jdk17_find); then echo "JDK 17: found at $J"; else echo "JDK 17: NOT FOUND — the build step would stop (run ./setup.sh first)"; fi
  echo "3 pull $SP -> $OUT/stock/ and check SHA-256 against $STOCK_SHA256"; echo "4 build ${WB:+with workbench $WB}${WB:-with apply.sh --base ${MOD:-<your mod APK>}}"
  echo "5 compare signer of installed build (${INST:-none}) with your key; uninstall only after typed confirmation"; echo "6 adb install -r"; exit 0; fi
say "3/6 pull original APK"; mkdir -p "$OUT/stock"; "${ADB[@]}" pull "$SP" "$OUT/stock/JmGOSetting_OS8.0.apk" >/dev/null
GOT=$(sha256sum "$OUT/stock/JmGOSetting_OS8.0.apk" | cut -d' ' -f1); echo "sha256=$GOT"
if [ "$GOT" = "$STOCK_SHA256" ]; then echo "known stock (8.1.1158)"; else echo "WARNING: stock differs from the pinned one; the private 1:1 pipeline will refuse it"; fi
say "4/6 build"
[ -x "$ROOT/tools/apktool_3.0.3.jar" ] || [ -f "$ROOT/tools/apktool_3.0.3.jar" ] || "$ROOT/setup.sh"
pin_jdk17 || die "JDK 17 required for the build (run ./setup.sh)"
if [ -n "$WB" ]; then "$WB/build.sh" --stock "$OUT/stock/JmGOSetting_OS8.0.apk" --out "$OUT/wb"; APK=$(ls "$OUT"/wb/l3/JMGO_SettingsPlus_*.apk)
else [ -n "$MOD" ] || die "public mode needs --mod <JMGO_SettingsPlus_EN.apk> (the community mod you obtained yourself; SHA-256 checked)"; "$ROOT/apply.sh" --base "$MOD" --out "$OUT/build"; APK=$(ls "$OUT"/build/JMGO_SettingsPlus_*.apk); fi
say "5/6 signature compatibility"
NEWSIG=$(apksigner verify --print-certs "$APK" | grep -m1 "SHA-256 digest" | awk '{print $NF}')
if [ -n "$INST" ]; then
  "${ADB[@]}" pull "$INST" "$OUT/installed.apk" >/dev/null; OLDSIG=$(apksigner verify --print-certs "$OUT/installed.apk" | grep -m1 "SHA-256 digest" | awk '{print $NF}')
  if [ "$OLDSIG" != "$NEWSIG" ]; then
    echo "The installed Settings+ is signed with a DIFFERENT key ($OLDSIG vs yours $NEWSIG)."
    echo "Android will refuse an in-place update. Uninstalling ERASES its settings (MQTT config, AutoRestore memory)."
    printf 'Type UNINSTALL to continue, anything else to abort: '; [ "$YES" = 1 ] && { echo "(--yes does NOT confirm this step)"; }; read -r A; [ "$A" = UNINSTALL ] || die "aborted by user"
    "${ADB[@]}" uninstall "$OUR_PKG"
  fi
fi
say "6/6 install"; "${ADB[@]}" install -r "$APK"; echo "Done. Rollback: reinstall the previous APK signed with the same key (see README)."
