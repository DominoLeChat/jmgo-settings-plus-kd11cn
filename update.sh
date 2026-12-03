#!/usr/bin/env bash
# Semi-automatic update of Settings+ from GitHub Releases, from a computer, with a settings backup first.
#   ./update.sh <IP> [port] [--check] [--yes] [--from DIR|https-URL] [--backup-only] [--restore FILE]
#  1. adb connect  2. check model/firmware  3. read installed version  4. read the release manifest (update.properties)
#  5. download the APK, check size + SHA-256 (+ signer if apksigner is installed)  6. back up settings to ./backups/
#  7. ask, then `adb install -r` (Android keeps the app's data on an in-place update)  8. confirm the new version
# --check: stop after 4.  --yes: do not ask before installing (never confirms an uninstall).
# --from: release folder or URL ending with / (default: latest release of the GitHub repo this folder was cloned from,
#         or of $SETTINGSPLUS_REPO=owner/name).
# --backup-only: steps 1-3 + 6 (backups go to ./backups/, or $SETTINGSPLUS_BACKUPS).  --restore FILE: push a backup made earlier and apply it in the app.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
REPO="${SETTINGSPLUS_REPO:-}"          # "owner/name" of the public repository publishing releases;
if [ -z "$REPO" ] && command -v git >/dev/null; then   # default: the GitHub repository this folder was cloned from
  REPO=$(git -C "$ROOT" remote get-url origin 2>/dev/null | sed -nE 's#^(https://github\.com/|git@github\.com:)([A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+)$#\2#p' | sed 's/\.git$//' || true); fi
PKG=com.jmgo.setting.clone; EXPECT_MODEL=KD11CN
RCV="$PKG/com.jmgo.setting.update.UpdateCommandReceiver"; EXT="/sdcard/Android/data/$PKG/files/backups"
IP="${1:-}"; [ -n "$IP" ] && [ "${IP#-}" = "$IP" ] || { sed -n 2,10p "$0"; exit 2; }; shift; PORT=5555
[[ "${1:-}" =~ ^[0-9]+$ ]] && { PORT="$1"; shift; }
CHECK=0 YES=0 FROM="" BONLY=0 RESTORE=""
while [ $# -gt 0 ]; do case "$1" in
  --check) CHECK=1; shift;; --yes) YES=1; shift;; --from) FROM="$2"; shift 2;;
  --backup-only) BONLY=1; shift;; --restore) RESTORE="$2"; shift 2;; *) echo "unknown option $1" >&2; exit 2;; esac; done
lc(){ printf '%s' "$1" | tr 'A-F' 'a-f'; }
sha256(){ if command -v sha256sum >/dev/null; then sha256sum "$1" | cut -d' ' -f1; else shasum -a 256 "$1" | cut -d' ' -f1; fi; }
say(){ printf '\n== %s\n' "$*"; }; die(){ echo "ERROR: $*" >&2; exit 1; }
command -v adb >/dev/null || die "adb not found (install android-tools-adb / platform-tools)"
DEV="$IP:$PORT"; ADB=(adb -s "$DEV"); WORK="$ROOT/out/update"; BKDIR="${SETTINGSPLUS_BACKUPS:-$ROOT/backups}"; mkdir -p "$WORK" "$BKDIR"

say "connect $DEV"; adb connect "$DEV" | grep -qiE "connected" || die "cannot connect (enable network debugging on the projector)"
MODEL=$("${ADB[@]}" shell getprop ro.product.model | tr -d '\r'); FW=$("${ADB[@]}" shell getprop ro.system_ext.build.version.incremental | tr -d '\r')
echo "model=$MODEL firmware=$FW"; [ "$MODEL" = "$EXPECT_MODEL" ] || die "model is '$MODEL', Settings+ supports $EXPECT_MODEL only"
INSTALLED=$("${ADB[@]}" shell dumpsys package "$PKG" | tr -d '\r' | grep -m1 -oE 'versionCode=[0-9]+' | cut -d= -f2 || true)
echo "installed Settings+: ${INSTALLED:-not installed}"

backup(){ # -> prints local file path, or nothing if the installed version cannot export
  local r; r=$("${ADB[@]}" shell am broadcast -n "$RCV" -a com.jmgo.setting.update.BACKUP 2>&1 | tr -d '\r' || true)
  if ! grep -q 'data="OK' <<<"$r"; then echo "WARNING: the installed version cannot export its settings (feature added in the open-source app)." >&2; return 0; fi
  local dst; dst="$BKDIR/settings-${INSTALLED}-$(date +%Y%m%d-%H%M%S).properties"
  "${ADB[@]}" pull "$EXT/latest.properties" "$dst" >/dev/null || { echo "WARNING: backup made on the projector but not copied ($EXT/latest.properties)" >&2; return 0; }
  echo "$dst"; }

if [ -n "$RESTORE" ]; then
  [ -f "$RESTORE" ] && head -c 4096 "$RESTORE" | grep -q "^meta.package=$PKG\$" || die "$RESTORE is not a Settings+ backup"
  [ -n "$INSTALLED" ] || die "install Settings+ first, then restore"
  say "restore $RESTORE"; "${ADB[@]}" push "$RESTORE" "$EXT/restore.properties" >/dev/null
  r=$("${ADB[@]}" shell am broadcast -n "$RCV" -a com.jmgo.setting.update.RESTORE | tr -d '\r'); echo "$r" | grep -o 'data=".*"' || echo "$r"
  grep -q 'data="OK' <<<"$r" || die "restore failed"; "${ADB[@]}" shell am force-stop "$PKG"; echo "Done. Open Settings+ again."; exit 0
fi
if [ "$BONLY" = 1 ]; then [ -n "$INSTALLED" ] || die "Settings+ is not installed"; say "backup"; f=$(backup); [ -n "$f" ] || die "no backup made"; echo "saved: $f"; exit 0; fi

say "release manifest"
if [ -z "$FROM" ]; then [[ "$REPO" =~ ^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$ ]] || die "no release source: set SETTINGSPLUS_REPO=owner/name or pass --from"; FROM="https://github.com/$REPO/releases/latest/download/"; fi
fetch(){ # src dst maxbytes
  if [[ "$FROM" =~ ^https:// ]]; then curl -fsSL --proto '=https' --max-filesize "$3" --retry 3 -o "$2" "$FROM$1" || die "download failed: $FROM$1 (no release yet, or private repository?)"
  elif [ -d "$FROM" ]; then cp "$FROM/$1" "$2" || die "missing $FROM/$1"; else die "--from must be a folder or an https:// URL ending with /"; fi; }
fetch update.properties "$WORK/update.properties" 16384
get(){ grep -m1 -E "^$1=" "$WORK/update.properties" | cut -d= -f2- | tr -d '\r' | sed 's/[[:space:]]*$//' || true; }
want(){ local v; v=$(get "$1"); [[ "$v" =~ ^$2$ ]] || die "manifest: invalid or missing '$1'"; printf '%s' "$v"; }
[ "$(get format)" = 1 ] || die "manifest: unsupported format"
[ "$(want package '[a-z][a-z0-9_.]+')" = "$PKG" ] || die "manifest is for another package"
VC=$(want versionCode '[0-9]{1,10}'); VN=$(want versionName '[A-Za-z0-9._+-]{1,40}'); APKN=$(want apk '[A-Za-z0-9][A-Za-z0-9._+-]{0,120}\.apk')
SIZE=$(want size '[0-9]{1,12}'); SHA=$(want sha256 '[0-9a-fA-F]{64}'); SIGNER=$(want signerSha256 '[0-9a-fA-F]{64}'); MINFW=$(get minFirmware)
echo "latest release: $VN (versionCode $VC)"
if [ -n "$MINFW" ]; then lowest=$(printf '%s\n%s\n' "$MINFW" "$FW" | sort -V | head -1); [ "$lowest" = "$MINFW" ] || die "firmware $FW is older than $MINFW required by this release"; fi
if [ -n "$INSTALLED" ] && [ "$VC" -le "$INSTALLED" ]; then echo "Already up to date."; exit 0; fi
[ "$CHECK" = 1 ] && { echo "Update available (run without --check to install)."; exit 0; }

say "download $APKN"; fetch "$APKN" "$WORK/$APKN" 209715200
[ "$(wc -c < "$WORK/$APKN" | tr -d ' ')" = "$SIZE" ] || die "size mismatch"; [ "$(sha256 "$WORK/$APKN")" = "$(lc "$SHA")" ] || die "SHA-256 mismatch (corrupted download)"
echo "size and SHA-256 OK"
if command -v apksigner >/dev/null; then
  s=$(apksigner verify --print-certs "$WORK/$APKN" | grep -m1 "SHA-256 digest" | awk '{print $NF}'); [ "$s" = "$(lc "$SIGNER")" ] || die "APK signer does not match the manifest"
  if [ -n "$INSTALLED" ]; then
    p=$("${ADB[@]}" shell pm path "$PKG" | tr -d '\r' | sed 's/^package://' | head -1); "${ADB[@]}" pull "$p" "$WORK/installed.apk" >/dev/null
    o=$(apksigner verify --print-certs "$WORK/installed.apk" | grep -m1 "SHA-256 digest" | awk '{print $NF}')
    if [ "$o" != "$s" ]; then
      echo "The installed Settings+ is signed with ANOTHER key: Android refuses an in-place update."
      echo "To switch, back up (./update.sh $IP --backup-only), uninstall (adb uninstall $PKG), install, then ./update.sh $IP --restore <file>."
      die "different signing key"; fi
  fi; echo "signature OK"
else echo "(apksigner not installed: signer not checked here; Android will still refuse an APK signed with another key, without losing data)"; fi

BK=""; if [ -n "$INSTALLED" ]; then say "back up settings"; BK=$(backup); [ -n "$BK" ] && echo "saved: $BK"; fi
if [ "$YES" != 1 ]; then printf '\nInstall %s over %s? [y/N] ' "$VN" "${INSTALLED:-nothing}"; read -r A; [[ "$A" =~ ^[yY] ]] || die "aborted"; fi
say "install"; "${ADB[@]}" install -r "$WORK/$APKN"
NOW=$("${ADB[@]}" shell dumpsys package "$PKG" | tr -d '\r' | grep -m1 -oE 'versionCode=[0-9]+' | cut -d= -f2 || true)
[ "$NOW" = "$VC" ] || die "installed versionCode is '$NOW', expected $VC"
echo "Done: Settings+ $VN installed.${BK:+ Settings backup: $BK (restore: ./update.sh $IP --restore $BK)}"
