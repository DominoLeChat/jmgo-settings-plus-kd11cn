#!/usr/bin/env bash
# Settings+ for JMGO KD11CN: install or update in one command, from a computer on the same network as the projector.
#
#   ./settingsplus.sh <projector IP> [port]             install, or update in place (settings kept, backup made first)
#   ./settingsplus.sh <projector IP> --update           first get the latest release of this folder (git), then the same
#   ./settingsplus.sh <projector IP> --check            read-only: what would happen
#   ./settingsplus.sh <projector IP> --backup           copy the app's settings to ./backups/
#   ./settingsplus.sh <projector IP> --restore FILE     put a backup back
#   extra option: --force-firmware (firmware other than 1.1.52.6, at your own risk)
#
# What it does: connects with adb, checks the model and firmware, copies the projector's ORIGINAL settings app
# (it stays installed and untouched) to check its version, builds Settings+ on this computer,
# signs it with your personal key (~/.settingsplus/, created on first run: back it up), installs it next to the
# original app and grants the permissions it needs. Nothing from the projector leaves this computer.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
APPDIR="${SETTINGSPLUS_APPDIR:-$ROOT/app}"; BUILD="${SETTINGSPLUS_BUILD:-$APPDIR/build.sh}"
KEYDIR="${SETTINGSPLUS_HOME:-$HOME/.settingsplus}"; BKDIR="${SETTINGSPLUS_BACKUPS:-$ROOT/backups}"; OUT="$ROOT/out"
PKG="${SETTINGSPLUS_PACKAGE:-org.settingsplus.kd11cn}"; STOCK_PKG=com.jmgo.setting.x
EXPECT_MODEL=KD11CN; EXPECT_FW=1.1.52.6; STOCK_SHA256=47ccbf02ca7f748c5b58c4da077cdd98eb33b021eeb21669007102708f8f4cc6
RCV="$PKG/com.jmgo.setting.update.UpdateCommandReceiver"; EXT="/sdcard/Android/data/$PKG/files/backups"

usage(){ sed -n 2,14p "$0"; exit 2; }
IP="${1:-}"; [ -n "$IP" ] && [ "${IP#-}" = "$IP" ] || usage; shift; PORT=5555
[[ "${1:-}" =~ ^[0-9]+$ ]] && { PORT="$1"; shift; }
MODE=install RESTORE="" FORCEFW=0 FETCHED=0
while [ $# -gt 0 ]; do case "$1" in
  --update) MODE=update; shift;; --check) MODE=check; shift;; --backup) MODE=backup; shift;;
  --restore) MODE=restore; RESTORE="${2:-}"; [ -n "$RESTORE" ] || usage; shift 2;;
  --force-firmware) FORCEFW=1; shift;; --fetched) FETCHED=1; shift;; *) echo "unknown option $1" >&2; usage;; esac; done

say(){ printf '\n== %s\n' "$*"; }; die(){ echo "ERROR: $*" >&2; exit 1; }
sha256(){ if command -v sha256sum >/dev/null; then sha256sum "$1" | cut -d' ' -f1; else shasum -a 256 "$1" | cut -d' ' -f1; fi; }
signer(){ apksigner verify --print-certs "$1" 2>/dev/null | grep -m1 "SHA-256 digest" | awk '{print $NF}'; }
src_version(){ read -r VN VC < "$APPDIR/VERSION" 2>/dev/null || die "app/VERSION not found: run this from the Settings+ folder"; }

# ---- 0. newest release of this folder (functions are read in full before running, so the re-exec is safe) ---
fetch_latest(){
  git -C "$ROOT" rev-parse --git-dir >/dev/null 2>&1 || die "--update needs a git clone of the repository; otherwise download the new release and run it"
  [ -z "$(git -C "$ROOT" status --porcelain --untracked-files=no)" ] || die "files of this folder were modified; undo that (git -C \"$ROOT\" stash) before --update"
  say "get the latest release"; git -C "$ROOT" fetch --quiet --tags origin || die "cannot reach the repository"
  local tag; tag=$(git -C "$ROOT" tag -l 'v[0-9]*' | sort -V | tail -1)
  if [ -n "$tag" ]; then git -C "$ROOT" -c advice.detachedHead=false checkout --quiet "$tag"; echo "source: release $tag"
  else git -C "$ROOT" pull --quiet --ff-only; echo "source: $(git -C "$ROOT" log -1 --format=%h) (no release tag yet)"; fi; }
if [ "$MODE" = update ] && [ "$FETCHED" = 0 ]; then
  fetch_latest
  if [ "$FORCEFW" = 1 ]; then exec "$ROOT/settingsplus.sh" "$IP" "$PORT" --update --fetched --force-firmware; fi
  exec "$ROOT/settingsplus.sh" "$IP" "$PORT" --update --fetched
fi

# ---- 1. device ---------------------------------------------------------------------------------------------
command -v adb >/dev/null || die "adb not found. Install Android platform-tools: https://developer.android.com/tools/releases/platform-tools"
DEV="$IP:$PORT"; ADB=(adb -s "$DEV")
say "connect to the projector ($DEV)"
adb connect "$DEV" | grep -qiE "connected" || die "cannot connect. On the projector, turn on network debugging, then accept the prompt that appears"
"${ADB[@]}" get-state >/dev/null 2>&1 || die "the projector did not authorise this computer: accept the debugging prompt on screen and run again"
MODEL=$("${ADB[@]}" shell getprop ro.product.model | tr -d '\r'); FW=$("${ADB[@]}" shell getprop ro.system_ext.build.version.incremental | tr -d '\r')
echo "model $MODEL, firmware $FW"
[ "$MODEL" = "$EXPECT_MODEL" ] || die "this projector is '$MODEL'; Settings+ supports $EXPECT_MODEL (JMGO N5S Ultra Max, Chinese version) only"
if [ "$FW" != "$EXPECT_FW" ]; then
  [ "$FORCEFW" = 1 ] || die "firmware $FW is not the supported $EXPECT_FW (add --force-firmware to try anyway, at your own risk)"
  echo "WARNING: unsupported firmware, forced"; fi
installed_vc(){ "${ADB[@]}" shell dumpsys package "$PKG" | tr -d '\r' | grep -m1 -oE 'versionCode=[0-9]+' | cut -d= -f2 || true; }
INSTALLED=$(installed_vc)
if [ -n "$INSTALLED" ]; then echo "Settings+ on the projector: version code $INSTALLED"; else echo "Settings+ on the projector: not installed"; fi

backup(){ # prints the local backup path, or nothing (with a warning) if the installed app cannot export
  mkdir -p "$BKDIR"; local r dst
  r=$("${ADB[@]}" shell am broadcast -n "$RCV" -a com.jmgo.setting.update.BACKUP 2>&1 | tr -d '\r' || true)
  grep -q 'data="OK' <<<"$r" || { echo "WARNING: the installed Settings+ could not export its settings" >&2; return 0; }
  dst="$BKDIR/settings-${INSTALLED:-0}-$(date +%Y%m%d-%H%M%S).properties"
  "${ADB[@]}" pull "$EXT/latest.properties" "$dst" >/dev/null 2>&1 || { echo "WARNING: backup made on the projector but not copied" >&2; return 0; }
  echo "$dst"; }
restore(){ # file
  "${ADB[@]}" push "$1" "$EXT/restore.properties" >/dev/null || die "cannot copy the backup to the projector"
  local r; r=$("${ADB[@]}" shell am broadcast -n "$RCV" -a com.jmgo.setting.update.RESTORE | tr -d '\r')
  grep -o 'data=".*"' <<<"$r" || echo "$r"
  grep -q 'data="OK' <<<"$r" || die "restore failed"
  "${ADB[@]}" shell am force-stop "$PKG"; }

case "$MODE" in
  backup)
    [ -n "$INSTALLED" ] || die "Settings+ is not installed"
    say "back up settings"; f=$(backup); [ -n "$f" ] || die "no backup made"; echo "saved: $f"; exit 0;;
  restore)
    [ -f "$RESTORE" ] && head -c 4096 "$RESTORE" | grep -q "^meta.package=$PKG\$" || die "$RESTORE is not a Settings+ backup"
    [ -n "$INSTALLED" ] || die "install Settings+ first, then restore"
    say "restore $RESTORE"; restore "$RESTORE"; echo "Done. Open Settings+ again."; exit 0;;
esac

# ---- 2. original settings app (read only, stays installed) -------------------------------------------------
SP=$("${ADB[@]}" shell pm path "$STOCK_PKG" | tr -d '\r' | sed 's/^package://' | head -1)
[ -n "$SP" ] || die "the original settings app ($STOCK_PKG) was not found on this projector"
src_version
if [ "$MODE" = check ]; then
  say "CHECK ONLY: nothing was changed"
  echo "original settings app: $SP"; echo "Settings+ to build: $VN (version code $VC)"
  if [ -f "$KEYDIR/key.jks" ]; then echo "signing key: $KEYDIR/key.jks"; else echo "signing key: none yet, one will be created in $KEYDIR"; fi
  if [ -n "$INSTALLED" ] && [ "$VC" -lt "$INSTALLED" ]; then echo "would REFUSE: the installed version is newer (use --update)"
  else echo "would build${INSTALLED:+, back up settings}, install and grant permissions"; fi
  exit 0; fi
if [ -n "$INSTALLED" ] && [ "$VC" -lt "$INSTALLED" ]; then die "the installed Settings+ ($INSTALLED) is newer than this folder ($VC). Run with --update"; fi
say "copy the original settings app (read only)"
mkdir -p "$OUT/stock"; STOCK="$OUT/stock/original-settings.apk"
"${ADB[@]}" pull "$SP" "$STOCK" >/dev/null || die "cannot copy $SP"
if [ "$(sha256 "$STOCK")" = "$STOCK_SHA256" ]; then echo "known version (8.1.1158)"
else echo "WARNING: not the tested version of the original app; features that depend on it may be missing"; fi

# ---- 3. tools and personal signing key ---------------------------------------------------------------------
need=0; for t in javac keytool apksigner zipalign; do command -v "$t" >/dev/null || need=1; done
if [ "$need" = 1 ]; then say "install build tools (once, a few minutes)"; "$ROOT/setup.sh"; fi
if [ ! -f "$KEYDIR/key.jks" ]; then
  say "create your personal signing key"
  mkdir -p "$KEYDIR"; chmod 700 "$KEYDIR"
  ( umask 077; head -c 32 /dev/urandom | od -An -tx1 | tr -d ' \n' > "$KEYDIR/key.pass" )
  SETTINGSPLUS_KS_PASS="$(cat "$KEYDIR/key.pass")" keytool -genkeypair -keystore "$KEYDIR/key.jks" -storetype PKCS12 \
    -alias settingsplus -keyalg RSA -keysize 3072 -validity 36500 -dname "CN=Settings+ personal key" \
    -storepass:env SETTINGSPLUS_KS_PASS >/dev/null 2>&1 || die "keytool could not create the key"
  chmod 600 "$KEYDIR/key.jks"
  echo "Created $KEYDIR/key.jks. BACK UP THIS FOLDER: future updates must be signed with the same key, otherwise"
  echo "the app has to be uninstalled first (the backups made by this script still let you restore your settings)."
fi

# ---- 4. build ----------------------------------------------------------------------------------------------
say "build Settings+ $VN on this computer"
mkdir -p "$OUT/app"; rm -f "$OUT"/app/SettingsPlus-*.apk
"$BUILD" --stock "$STOCK" --keystore "$KEYDIR/key.jks" --ks-alias settingsplus --ks-pass "file:$KEYDIR/key.pass" \
  --app-id "$PKG" --out "$OUT/app" || die "build failed (see the messages above)"
APK=$(ls -t "$OUT"/app/SettingsPlus-*.apk 2>/dev/null | head -1 || true); [ -n "$APK" ] || die "the build produced no APK"

# ---- 5. back up, install -----------------------------------------------------------------------------------
BK="" RESTORE_AFTER=""
if [ -n "$INSTALLED" ]; then
  say "back up your settings"; BK=$(backup); [ -n "$BK" ] && echo "saved: $BK"
  p=$("${ADB[@]}" shell pm path "$PKG" | tr -d '\r' | sed 's/^package://' | head -1)
  "${ADB[@]}" pull "$p" "$OUT/installed.apk" >/dev/null
  if [ "$(signer "$OUT/installed.apk")" != "$(signer "$APK")" ]; then
    echo; echo "The installed Settings+ was signed with ANOTHER key (another computer, or a lost $KEYDIR)."
    echo "Android cannot update it in place: it must be uninstalled first."
    if [ -n "$BK" ]; then echo "Your settings were saved and will be put back."; else echo "Its settings could NOT be saved and will be LOST."; fi
    printf 'Type UNINSTALL to continue, anything else to stop: '; read -r A
    [ "$A" = UNINSTALL ] || die "stopped, nothing changed"
    "${ADB[@]}" uninstall "$PKG" >/dev/null; RESTORE_AFTER="$BK"
  fi
fi
say "install"; "${ADB[@]}" install -r "$APK" | tail -1
NOW=$(installed_vc); [ "$NOW" = "$VC" ] || die "after installing, the projector reports version code '$NOW' instead of $VC"

# ---- 6. permissions (one adb shell command per line of app/permissions.txt; {pkg} = app id) ----------------
say "grant permissions"
PERMS="$APPDIR/permissions.txt"; ok=0; bad=0
ALLOWED='^(dumpsys deviceidle whitelist \+[A-Za-z0-9_.]+|pm grant [A-Za-z0-9_.]+ [A-Za-z0-9_.]+|appops set [A-Za-z0-9_.]+ [A-Za-z0-9_]+ (allow|ignore|deny|default)|settings put (secure|global|system) [A-Za-z0-9_.]+ [A-Za-z0-9_.:/-]+)$'
if [ -f "$PERMS" ]; then
  while IFS= read -r line || [ -n "$line" ]; do
    line="${line%$'\r'}"; case "$line" in ''|'#'*) continue;; esac
    cmd="${line//\{pkg\}/$PKG}"
    if ! [[ "$cmd" =~ $ALLOWED ]]; then echo "skipped (not an allowed command): $line"; bad=$((bad+1)); continue; fi
    if "${ADB[@]}" shell "$cmd" </dev/null >/dev/null 2>&1; then ok=$((ok+1)); else echo "failed: $cmd"; bad=$((bad+1)); fi
  done < "$PERMS"
else echo "(no $PERMS)"; fi
echo "$ok granted, $bad not granted"
if [ -n "$RESTORE_AFTER" ]; then say "put your settings back"; restore "$RESTORE_AFTER"; fi

echo; echo "Done: Settings+ $VN is installed next to the original settings app. Open it from the app list."
if [ -n "$BK" ]; then echo "Settings backup: $BK"; fi
exit 0
