#!/usr/bin/env bash
# Settings+ for JMGO KD11CN: install from a computer in one command. Later updates can be done in the app itself
# (System > Updates & backup), without a computer.
#
#   ./settingsplus.sh <projector IP>[:port]          install the latest STABLE release (or update to it); without a port,
#                                                    the ADB port is found automatically (it may be random)
#   ./settingsplus.sh <projector IP> --alpha         same with the latest ALPHA (test) release
#   ./settingsplus.sh <projector IP> --check         read-only: show what would happen
#   ./settingsplus.sh <projector IP> --backup        copy the app's settings to ./backups/
#   ./settingsplus.sh <projector IP> --restore FILE  put a backup back
#   ./settingsplus.sh <projector IP> --l11           install the patched ORIGINAL settings app (identical to the tested L11) from the
#                                                    latest release; add --alpha for test releases, or --build to make it
#                                                    on this computer from your own projector's settings app
#   ./settingsplus.sh <projector IP> --build         developers: build from this folder and sign with your own key
#                                                    (~/.settingsplus/); such a build cannot take in-app updates
#   other options: --update (first refresh this folder from git)  --force-firmware (other firmware, at your own risk)
#                  --no-settings-key (do not turn on the remote keys service: the settings key keeps opening the original menu)
#
# Every install: checks model and firmware, verifies the APK (size, SHA-256, signing key), backs up the settings if
# Settings+ is already installed, installs it next to the original settings app (which stays untouched) and grants
# the permissions listed in app/permissions.txt, then turns on the remote keys service (L11: its own SettingsButtonAccessibilityService) so that the remote's
# settings key opens Settings+ (other accessibility services are kept).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
APPDIR="${SETTINGSPLUS_APPDIR:-$ROOT/app}"; BUILD="${SETTINGSPLUS_BUILD:-$APPDIR/build.sh}"
KEYDIR="${SETTINGSPLUS_HOME:-$HOME/.settingsplus}"; BKDIR="${SETTINGSPLUS_BACKUPS:-$ROOT/backups}"; OUT="$ROOT/out"
PKG="${SETTINGSPLUS_PACKAGE:-org.settingsplus.kd11cn}"; STOCK_PKG=com.jmgo.setting.x
EXPECT_MODEL=KD11CN; EXPECT_FW=1.1.52.6; STOCK_SHA256=47ccbf02ca7f748c5b58c4da077cdd98eb33b021eeb21669007102708f8f4cc6
RCV="$PKG/com.jmgo.setting.update.UpdateCommandReceiver"; EXT="/sdcard/Android/data/$PKG/files/backups"
REPO="${SETTINGSPLUS_REPO:-}"   # owner/name publishing the releases; default: the GitHub repository this folder was cloned from
if [ -z "$REPO" ] && command -v git >/dev/null; then
  REPO=$(git -C "$ROOT" remote get-url origin 2>/dev/null | sed -nE 's#^(https://github\.com/|git@github\.com:)([A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+)$#\2#p' | sed 's/\.git$//' || true); fi
FROM="${SETTINGSPLUS_FROM:-}"   # tests/offline: a folder holding <channel>.properties and the APK, instead of GitHub

usage(){ sed -n 2,21p "$0"; exit 2; }
IP="${1:-}"; [ -n "$IP" ] && [ "${IP#-}" = "$IP" ] || usage; shift; PORT=""
if [[ "$IP" =~ ^([^:]+):([0-9]+)$ ]]; then IP="${BASH_REMATCH[1]}"; PORT="${BASH_REMATCH[2]}"; fi   # host:port
[[ "${1:-}" =~ ^[0-9]+$ ]] && { PORT="$1"; shift; }
L11=0 CHPFX=""
MODE=install RESTORE="" FORCEFW=0 FETCHED=0 SRC=release CH=stable UPDATE=0 KEYSVC=1
ARGS=("$@")
while [ $# -gt 0 ]; do case "$1" in
  --check) MODE=check; shift;; --backup) MODE=backup; shift;;
  --restore) MODE=restore; RESTORE="${2:-}"; [ -n "$RESTORE" ] || usage; shift 2;;
  --alpha) CH=alpha; shift;; --build) SRC=build; shift;; --update) UPDATE=1; shift;;
  --force-firmware) FORCEFW=1; shift;; --no-settings-key) KEYSVC=0; shift;; --l11) L11=1; shift;; --fetched) FETCHED=1; shift;; *) echo "unknown option $1" >&2; usage;; esac; done

if [ "$L11" = 1 ]; then   # the patched ORIGINAL settings app (identical to the tested L11) instead of the stand-alone app
  PKG=com.jmgo.setting.clone; CHPFX=l11-; KEYSVC_CLASS=com.jmgo.setting.recovery.SettingsButtonAccessibilityService; RCV="$PKG/com.jmgo.setting.update.UpdateCommandReceiver"; EXT="/sdcard/Android/data/$PKG/files/backups"; fi

say(){ printf '\n== %s\n' "$*"; }; die(){ echo "ERROR: $*" >&2; exit 1; }
sha256(){ if command -v sha256sum >/dev/null; then sha256sum "$1" | cut -d' ' -f1; else shasum -a 256 "$1" | cut -d' ' -f1; fi; }
lc(){ printf '%s' "$1" | tr 'A-F' 'a-f'; }
signer(){ command -v apksigner >/dev/null || return 0; apksigner verify --print-certs "$1" 2>/dev/null | grep -m1 "SHA-256 digest" | awk '{print $NF}'; }

# ---- 0. refresh this folder (functions are read in full before running, so the re-exec is safe) ------------
fetch_latest(){
  git -C "$ROOT" rev-parse --git-dir >/dev/null 2>&1 || die "--update needs a git clone of the repository"
  [ -z "$(git -C "$ROOT" status --porcelain --untracked-files=no)" ] || die "files of this folder were modified; undo that (git -C \"$ROOT\" stash) before --update"
  say "get the latest release of this folder"; git -C "$ROOT" fetch --quiet --tags origin || die "cannot reach the repository"
  local tag; tag=$(git -C "$ROOT" tag -l 'v[0-9]*' | grep -v -- - | sort -V | tail -1 || true)
  [ "$CH" = alpha ] && tag=$(git -C "$ROOT" tag -l 'v[0-9]*' | sort -V | tail -1 || true)
  if [ -n "$tag" ]; then git -C "$ROOT" -c advice.detachedHead=false checkout --quiet "$tag"; echo "folder: release $tag"
  else git -C "$ROOT" pull --quiet --ff-only; echo "folder: $(git -C "$ROOT" log -1 --format=%h) (no release tag yet)"; fi; }
if [ "$UPDATE" = 1 ] && [ "$FETCHED" = 0 ]; then fetch_latest; exec "$ROOT/settingsplus.sh" "$IP${PORT:+:$PORT}" "${ARGS[@]}" --fetched; fi

# ---- 1. device ---------------------------------------------------------------------------------------------
command -v adb >/dev/null || die "adb not found. Install Android platform-tools: https://developer.android.com/tools/releases/platform-tools"
try_port(){ adb connect "$IP:$1" 2>/dev/null | grep -qiE "^(already )?connected" && PORT="$1"; }
scan_ports(){   # TCP ports of $IP that accept a connection, in [$1,$2]; a closed port answers at once, a silent one is given 1 s
  local a=$1 b=$2 n=${SETTINGSPLUS_SCAN_BATCH:-300} t p i
  t=$(mktemp "${TMPDIR:-/tmp}/sp-scan.XXXXXX")
  for ((p=a; p<=b; p+=n)); do
    for ((i=p; i<p+n && i<=b; i++)); do { (exec 3<>"/dev/tcp/$IP/$i") 2>/dev/null && echo "$i" >> "$t"; } & done
    for i in 1 2 3 4 5 6 7 8 9 10; do [ -z "$(jobs -pr)" ] && break; sleep 0.1; done
    kill $(jobs -pr) 2>/dev/null || true; wait 2>/dev/null || true
    if [ -s "$t" ]; then sort -n "$t"; : > "$t"; fi
  done; rm -f "$t"; }
find_port(){
  local p
  # 1. already connected from this computer
  for p in $(adb devices 2>/dev/null | awk -v h="$IP" 'index($1, h":")==1 && $2=="device" {sub(/.*:/, "", $1); print $1}'); do try_port "$p" && return 0; done
  # 2. announced on the network (Android wireless debugging)
  for p in $(adb mdns services 2>/dev/null | awk -v h="$IP" '{for (i=1;i<=NF;i++) if (index($i, h":")==1) {sub(/.*:/, "", $i); print $i}}'); do try_port "$p" && return 0; done
  # 3. the classic port
  try_port 5555 && return 0
  # 4. search: try every open port of the projector
  echo "searching the projector's ADB port (this can take a minute)..."
  local r="${SETTINGSPLUS_SCAN_RANGE:-30000-65535}"
  while read -r p; do [ -n "$p" ] && [ "$p" != 5555 ] && try_port "$p" && return 0; done < <(scan_ports "${r%-*}" "${r#*-}")
  return 1; }
say "connect to the projector ($IP${PORT:+:$PORT})"
if [ -n "$PORT" ]; then try_port "$PORT" || die "cannot connect to $IP:$PORT. On the projector, turn on network debugging, then accept the prompt that appears"
else find_port || die "cannot connect to $IP: no ADB port answers. On the projector, turn on network debugging (check the IP address), then run again"
  echo "ADB port found: $PORT"; fi
DEV="$IP:$PORT"; ADB=(adb -s "$DEV")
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

# ---- 2a. official release (default) ------------------------------------------------------------------------
fetch(){ # name dst maxbytes [tag]
  if [ -n "$FROM" ]; then cp "$FROM/$1" "$2" 2>/dev/null || die "missing $FROM/$1"; return; fi
  [[ "$REPO" =~ ^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$ ]] || die "unknown repository: run this from a git clone, or set SETTINGSPLUS_REPO=owner/name"
  curl -fsSL --proto '=https' --max-filesize "$3" --retry 3 -o "$2" "https://github.com/$REPO/releases/download/$4/$1" \
    || die "cannot download $1 (no release published yet, or no internet)"; }
release_apk(){
  mkdir -p "$OUT/release"; local m="$OUT/release/$CHPFX$CH.properties"
  say "latest $CH release"; fetch "$CHPFX$CH.properties" "$m" 16384 channels
  get(){ grep -m1 -E "^$1=" "$m" | cut -d= -f2- | tr -d '\r' | sed 's/[[:space:]]*$//' || true; }
  want(){ local v; v=$(get "$2"); [[ "$v" =~ ^$3$ ]] || die "channel file: invalid or missing '$2'"; printf -v "$1" '%s' "$v"; }   # var key regex
  [ "$(get format)" = 1 ] || die "channel file: unsupported format"; [ "$(get channel)" = "$CH" ] || die "channel file: wrong channel"
  local P; want P package '[a-z][a-z0-9_.]+'; [ "$P" = "$PKG" ] || die "channel file is for another app"
  want VC versionCode '[0-9]{1,10}'; want VN versionName '[A-Za-z0-9._+-]{1,40}'; want TAG tag 'v[0-9][A-Za-z0-9._+-]{0,40}'
  want APKN apk '[A-Za-z0-9][A-Za-z0-9._+-]{0,120}\.apk'; want SIZE size '[0-9]{1,12}'
  want SHA sha256 '[0-9a-fA-F]{64}'; want EXPECT_SIGNER signerSha256 '[0-9a-fA-F]{64}'; EXPECT_SIGNER=$(lc "$EXPECT_SIGNER"); MINFW=$(get minFirmware)
  echo "Settings+ $VN (version code $VC)"
  if [ -n "$MINFW" ] && [ "$(printf '%s\n%s\n' "$MINFW" "$FW" | sort -V | head -1)" != "$MINFW" ]; then die "this release needs firmware $MINFW or newer"; fi
  [ "$MODE" = check ] && return 0
  if [ -n "$INSTALLED" ] && [ "$VC" -le "$INSTALLED" ]; then return 0; fi
  APK="$OUT/release/$APKN"; say "download $APKN"; fetch "$APKN" "$APK" 209715200 "$TAG"
  [ "$(wc -c < "$APK" | tr -d ' ')" = "$SIZE" ] || die "size mismatch (download damaged?)"
  [ "$(sha256 "$APK")" = "$(lc "$SHA")" ] || die "SHA-256 mismatch (download damaged?)"
  local s; s=$(signer "$APK"); if [ -n "$s" ] && [ "$s" != "$EXPECT_SIGNER" ]; then die "the APK is not signed with the project key"; fi
  echo "size, SHA-256 and signature OK"; }

# ---- 2b. local build (developers) ---------------------------------------------------------------------------
build_apk(){
  local VF="$APPDIR/VERSION"; [ "$L11" = 1 ] && VF="$ROOT/l11/VERSION"
  read -r VN VC < "$VF" 2>/dev/null || die "app/VERSION not found: run this from the Settings+ folder"
  echo "Settings+ $VN (version code $VC), built from this folder"
  [ "$MODE" = check ] && return 0
  if [ -n "$INSTALLED" ] && [ "$VC" -lt "$INSTALLED" ]; then die "the installed Settings+ ($INSTALLED) is newer than this folder ($VC). Run with --update"; fi
  SP=$("${ADB[@]}" shell pm path "$STOCK_PKG" | tr -d '\r' | sed 's/^package://' | head -1)
  [ -n "$SP" ] || die "the original settings app ($STOCK_PKG) was not found on this projector"
  say "copy the original settings app (read only, to check its version)"
  mkdir -p "$OUT/stock"; STOCK="$OUT/stock/original-settings.apk"; "${ADB[@]}" pull "$SP" "$STOCK" >/dev/null || die "cannot copy $SP"
  if [ "$(sha256 "$STOCK")" = "$STOCK_SHA256" ]; then echo "known version (8.1.1158)"; else echo "WARNING: not the tested version of the original app"; fi
  local need=0 t; for t in javac keytool apksigner zipalign; do command -v "$t" >/dev/null || need=1; done
  if [ "$need" = 1 ]; then say "install build tools (once, a few minutes)"; "$ROOT/setup.sh"; fi
  if [ ! -f "$KEYDIR/key.jks" ]; then
    say "create your personal signing key"
    mkdir -p "$KEYDIR"; chmod 700 "$KEYDIR"
    ( umask 077; head -c 32 /dev/urandom | od -An -tx1 | tr -d ' \n' > "$KEYDIR/key.pass" )
    SETTINGSPLUS_KS_PASS="$(cat "$KEYDIR/key.pass")" keytool -genkeypair -keystore "$KEYDIR/key.jks" -storetype PKCS12 \
      -alias settingsplus -keyalg RSA -keysize 3072 -validity 36500 -dname "CN=SettingsPlus personal key" \
      -storepass:env SETTINGSPLUS_KS_PASS >/dev/null 2>&1 || die "keytool could not create the key"
    chmod 600 "$KEYDIR/key.jks"
    echo "Created $KEYDIR/key.jks. Back up this folder: builds signed with another key cannot update this one."
  fi
  if [ "$L11" = 1 ]; then
    say "get the L11 build inputs"; mkdir -p "$OUT/l11dl"
    fetch l11-inputs.tar.xz "$OUT/l11dl/l11-inputs.tar.xz" 104857600 l11-inputs
    fetch l11-inputs.tar.xz.sha256 "$OUT/l11dl/l11-inputs.tar.xz.sha256" 4096 l11-inputs
    [ "$(sha256 "$OUT/l11dl/l11-inputs.tar.xz")" = "$(cut -d' ' -f1 "$OUT/l11dl/l11-inputs.tar.xz.sha256")" ] || die "build inputs: SHA-256 mismatch"
    rm -rf "$OUT/l11-inputs"; tar -xJf "$OUT/l11dl/l11-inputs.tar.xz" -C "$OUT/l11dl" && rm -rf "$OUT/l11in" && mv "$OUT/l11dl/l11-inputs" "$OUT/l11in"
    say "build Settings+ L11 $VN on this computer (about 2 minutes; the result is checked against the tested L11)"
    "$ROOT/l11/build.sh" --stock "$STOCK" --inputs "$OUT/l11in" --out "$OUT/l11build" --repo "${REPO:-}" \
      --keystore "$KEYDIR/key.jks" --ks-alias settingsplus --ks-pass "file:$KEYDIR/key.pass" || die "build failed (see the messages above)"
    APK=$(ls -t "$OUT"/l11build/SettingsPlus-L11-*.apk 2>/dev/null | head -1 || true); [ -n "$APK" ] || die "the build produced no APK"; return 0
  fi
  say "build Settings+ $VN on this computer"
  mkdir -p "$OUT/app"; rm -f "$OUT"/app/SettingsPlus-*.apk
  "$BUILD" --stock "$STOCK" --keystore "$KEYDIR/key.jks" --ks-alias settingsplus --ks-pass "file:$KEYDIR/key.pass" \
    --app-id "$PKG" --out "$OUT/app" || die "build failed (see the messages above)"
  APK=$(ls -t "$OUT"/app/SettingsPlus-*.apk 2>/dev/null | head -1 || true); [ -n "$APK" ] || die "the build produced no APK"; }

APK="" EXPECT_SIGNER=""
if [ "$SRC" = build ]; then build_apk; else release_apk; fi
if [ "$MODE" = check ]; then
  say "CHECK ONLY: nothing was changed"
  if [ -n "$INSTALLED" ] && [ "$VC" -lt "$INSTALLED" ]; then echo "would REFUSE: the installed version is newer"
  elif [ -n "$INSTALLED" ] && [ "$VC" = "$INSTALLED" ] && [ "$SRC" = release ]; then echo "already up to date"
  else echo "would ${INSTALLED:+back up settings, }install $VN and grant permissions"; fi
  exit 0; fi
SKIPINSTALL=0
if [ -z "$APK" ]; then echo; echo "Already up to date ($VN): permissions are granted again below."; SKIPINSTALL=1; fi

# ---- 3. back up, install -----------------------------------------------------------------------------------
BK="" RESTORE_AFTER=""
if [ "$SKIPINSTALL" = 0 ] && [ -n "$INSTALLED" ]; then
  say "back up your settings"; BK=$(backup); [ -n "$BK" ] && echo "saved: $BK"
  p=$("${ADB[@]}" shell pm path "$PKG" | tr -d '\r' | sed 's/^package://' | head -1)
  "${ADB[@]}" pull "$p" "$OUT/installed.apk" >/dev/null
  old=$(signer "$OUT/installed.apk"); new=$(signer "$APK")
  if [ -n "$old" ] && [ "$old" != "$new" ]; then
    echo; echo "The installed Settings+ was signed with ANOTHER key (a personal --build, or the other way round)."
    echo "Android cannot update it in place: it must be uninstalled first."
    if [ -n "$BK" ]; then echo "Your settings were saved and will be put back."; else echo "Its settings could NOT be saved and will be LOST."; fi
    printf 'Type UNINSTALL to continue, anything else to stop: '; read -r A
    [ "$A" = UNINSTALL ] || die "stopped, nothing changed"
    "${ADB[@]}" uninstall "$PKG" >/dev/null; RESTORE_AFTER="$BK"
  fi
fi
if [ "$SKIPINSTALL" = 0 ]; then
  say "install"; "${ADB[@]}" install -r "$APK" | tail -1
  NOW=$(installed_vc); [ "$NOW" = "$VC" ] || die "after installing, the projector reports version code '$NOW' instead of $VC"
fi

# ---- 4. permissions (one adb shell command per line of app/permissions.txt; {pkg} = app id) ----------------
say "grant permissions"
PERMS="$APPDIR/permissions.txt"; [ "$L11" = 1 ] && PERMS="$ROOT/l11/permissions.txt"; ok=0; bad=0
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

# ---- 5. settings key: the remote keys accessibility service, added to the ones already enabled ----------------
enable_key_service(){
  local svc="$PKG/${KEYSVC_CLASS:-org.settingsplus.key.SettingsKeyService}" cur new
  cur=$("${ADB[@]}" shell "settings get secure enabled_accessibility_services" </dev/null | tr -d '\r' || true)
  [ "$cur" = null ] && cur=""
  case ":$cur:" in *":$svc:"*|*":$PKG/.key.SettingsKeyService:"*) echo "already on"; return 0;; esac
  [[ "$cur" =~ ^[A-Za-z0-9_.:/\$-]*$ ]] || { echo "not changed (unexpected accessibility list); enable \"Settings+ remote keys\" in Accessibility"; return 0; }
  if [ -n "$cur" ]; then new="$cur:$svc"; else new="$svc"; fi
  if "${ADB[@]}" shell "settings put secure enabled_accessibility_services '$new'" </dev/null >/dev/null 2>&1 \
     && "${ADB[@]}" shell "settings put secure accessibility_enabled 1" </dev/null >/dev/null 2>&1; then echo "on: the settings key opens Settings+"
  else echo "failed: enable \"Settings+ remote keys\" in Android's Accessibility settings"; fi; }
if [ "$KEYSVC" = 1 ]; then say "settings key"; enable_key_service; fi
if [ -n "$RESTORE_AFTER" ]; then say "put your settings back"; restore "$RESTORE_AFTER"; fi

echo; echo "Done: Settings+ $VN is installed next to the original settings app."
if [ "$KEYSVC" = 1 ]; then echo "Press the settings key of the remote to open it (long press: original settings)."; else echo "Open it from the app list."; fi
[ "$SRC" = release ] && echo "Next updates: in Settings+, System > Updates & backup (channel: $CH). No computer needed."
if [ -n "$BK" ]; then echo "Settings backup: $BK"; fi
exit 0
