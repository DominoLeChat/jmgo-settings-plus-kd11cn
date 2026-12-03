#!/usr/bin/env bash
# Offline test of install-l11.sh: fake adb, fake app build, fake keytool/apksigner/zipalign (no device, no network).
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"; mkdir -p "$ROOT/out"; D="$(mktemp -d "$ROOT/out/ts.XXXX")"; trap 'rm -rf "$D"' EXIT
mkdir -p "$D/bin" "$D/dev" "$D/app"
cat > "$D/bin/adb" <<'FAKE'
#!/usr/bin/env bash
[ "$1" = "-s" ] && shift 2
S="$FAKE_STATE"; echo "$*" >> "$S/adb.log"
case "$1" in
 connect) if [ -z "${FAKE_PORT:-}" ] || [ "${2##*:}" = "$FAKE_PORT" ]; then echo "connected to $2"; else echo "failed to connect to $2"; fi;;
 devices) echo "List of devices attached"; [ -n "${FAKE_DEVICES:-}" ] && printf '%s\tdevice\n' "$FAKE_DEVICES";;
 mdns) [ -n "${FAKE_MDNS:-}" ] && printf 'List of discovered mdns services\nadb-X1\t_adb-tls-connect._tcp\t%s\n' "$FAKE_MDNS";;
 get-state) echo device;;
 install) cp "$3" "$S/installed.apk"; grep -o 'vc=[0-9]*' "$3" | cut -d= -f2 > "$S/vc"; echo Success;;
 uninstall) rm -f "$S/vc" "$S/installed.apk"; echo Success;;
 pull) case "$2" in */latest.properties) [ -f "$S/backup" ] && cp "$S/backup" "$3";; */stock.apk) echo stock > "$3";; *) cp "$S/installed.apk" "$3";; esac;;
 push) cp "$2" "$S/pushed";;
 shell) case "$2 $3" in
   "getprop ro.product.model") echo "${FAKE_MODEL:-KD11CN}";;
   "getprop ro.system_ext.build.version.incremental") echo "${FAKE_FW:-1.1.52.6}";;
   "dumpsys package") [ -s "$S/vc" ] && echo "    versionCode=$(cat "$S/vc") minSdk=21 targetSdk=28";;
   "pm path") if [ "$4" = com.jmgo.setting.x ]; then echo "package:/system_ext/app/x/stock.apk"; elif [ -s "$S/vc" ]; then echo "package:/data/app/sp/base.apk"; fi;;
   "am broadcast") if [ -n "${FAKE_NO_RCV:-}" ]; then echo "Broadcast completed: result=0"; else
        printf 'meta.package=com.jmgo.setting.clone\nmeta.versionCode=3\n' > "$S/backup"
        echo 'Broadcast completed: result=0, data="OK 12 values; /sdcard/x"'; fi;;
   "am force-stop") ;;
   "settings get secure enabled_accessibility_services"*) cat "$S/a11y" 2>/dev/null || echo null;;
   "settings put secure enabled_accessibility_services"*|"settings put secure accessibility_enabled"*) echo "$2" >> "$S/a11yput";;
   "pm grant"*|"appops set"*|"settings put"*|"dumpsys deviceidle"*) echo "$2 $3 $4 $5 $6" >> "$S/granted";;
   *) echo "UNEXPECTED adb $*" >&2; exit 9;; esac;;
 *) echo "UNEXPECTED adb $*" >&2; exit 9;;
esac
FAKE
cat > "$D/app/build.sh" <<'FAKE'
#!/usr/bin/env bash
echo "$*" > "$FAKE_STATE/build.args"; out=""; while [ $# -gt 0 ]; do [ "$1" = --out ] && out="$2"; shift; done
mkdir -p "$out"; read -r n c < "$(dirname "$0")/VERSION"; printf 'apk vc=%s signer=%s\n' "$c" "${FAKE_SIGNER:-mine}" > "$out/SettingsPlus-L11-$n.apk"
FAKE
cat > "$D/bin/apksigner" <<'FAKE'
#!/usr/bin/env bash
s=$(grep -o 'signer=[a-z]*' "${@: -1}" | cut -d= -f2); [ -n "$s" ] || exit 1
[ "${2:-}" = --print-certs ] && printf 'Signer #1 certificate SHA-256 digest: %s\n' "$(printf '%s' "$s" | sha256sum | cut -d' ' -f1)"; exit 0
FAKE
cat > "$D/bin/aapt" <<'FAKE'
#!/usr/bin/env bash
vc=$(grep -o 'vc=[0-9]*' "$3" | cut -d= -f2); vn=$(grep -o 'vn=[0-9a-z.-]*' "$3" | cut -d= -f2)
echo "package: name='${FAKE_PKG:-com.jmgo.setting.clone}' versionCode='$vc' versionName='$vn' platformBuildVersionName='9'"
FAKE
printf '#!/usr/bin/env bash\nwhile [ $# -gt 0 ]; do [ "$1" = -keystore ] && echo key > "$2"; shift; done\n' > "$D/bin/keytool"
printf '#!/usr/bin/env bash\nexit 0\n' > "$D/bin/zipalign"; printf '#!/usr/bin/env bash\nexit 0\n' > "$D/bin/javac"
chmod +x "$D/bin/"* "$D/app/build.sh"
printf '# comment\npm grant {pkg} android.permission.WRITE_SECURE_SETTINGS\nappops set {pkg} SYSTEM_ALERT_WINDOW allow\nsettings put secure x {pkg}/a.B\ndumpsys deviceidle whitelist +{pkg}\nrm -rf /sdcard\npm grant {pkg} x;reboot\n' > "$D/app/permissions.txt"
export PATH="$D/bin:$PATH" FAKE_STATE="$D/dev" SETTINGSPLUS_APPDIR="$D/app" SETTINGSPLUS_HOME="$D/home" SETTINGSPLUS_BACKUPS="$D/backups"
reset(){ rm -rf "$D/dev/"* "$D/backups"; [ -n "${1:-}" ] && { echo "$1" > "$D/dev/vc"; printf 'apk vc=%s signer=%s\n' "$1" "${2:-mine}" > "$D/dev/installed.apk"; }; echo "1.0.0 ${VC:-4000}" > "$D/app/VERSION"; }
fail=0; chk(){ if eval "$2"; then echo "PASS $1"; else echo "FAIL $1"; echo "$out" | tail -6; fail=1; fi; }
S(){ "$ROOT/install-l11.sh" 192.0.2.10 "$@" 2>&1; }
R(){ "$ROOT/install-l11.sh" 192.0.2.10 --release "$@" 2>&1; }
installs(){ grep -c '^install' "$D/dev/adb.log"; }

reset; out=$("$ROOT/install-l11.sh" 192.0.2.10:37123 --build --check 2>&1); chk "host:port is split, not suffixed with :5555" '[ $? -eq 0 ] && grep -qx "connect 192.0.2.10:37123" "$D/dev/adb.log"'
reset; out=$("$ROOT/install-l11.sh" 192.0.2.10 37123 --build --check 2>&1); chk "separate port argument still works" '[ $? -eq 0 ] && grep -qx "connect 192.0.2.10:37123" "$D/dev/adb.log"'
reset; out=$(S --check); chk "default port 5555" '[ $? -eq 0 ] && grep -qx "connect 192.0.2.10:5555" "$D/dev/adb.log"'
reset; out=$(FAKE_PORT=41234 FAKE_DEVICES=192.0.2.10:41234 S --check); chk "port found among connected devices" '[ $? -eq 0 ] && grep -q "ADB port found: 41234" <<<"$out" && ! grep -q "connect 192.0.2.10:5555" "$D/dev/adb.log"'
reset; out=$(FAKE_PORT=41235 FAKE_MDNS=192.0.2.10:41235 S --check); chk "port found by mDNS" '[ $? -eq 0 ] && grep -q "ADB port found: 41235" <<<"$out"'
P=$(python3 -c 'import socket;s=socket.socket();s.bind(("127.0.0.1",0));print(s.getsockname()[1])')
python3 -c "import socket,time;s=socket.socket();s.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1);s.bind(('127.0.0.1',$P));s.listen(5);time.sleep(30)" & LP=$!; sleep 0.5
reset; out=$(FAKE_PORT=$P SETTINGSPLUS_SCAN_RANGE=$((P-40))-$((P+40)) SETTINGSPLUS_SCAN_BATCH=25 "$ROOT/install-l11.sh" 127.0.0.1 --build --check 2>&1); chk "port found by scanning" '[ $? -eq 0 ] && grep -q "ADB port found: $P" <<<"$out" && grep -qx "connect 127.0.0.1:5555" "$D/dev/adb.log"'
reset; out=$(FAKE_PORT=1 SETTINGSPLUS_SCAN_RANGE=$((P+1))-$((P+20)) "$ROOT/install-l11.sh" 127.0.0.1 --build --check 2>&1); chk "no port: clear error" '[ $? -ne 0 ] && grep -q "no ADB port answers" <<<"$out"'
kill $LP 2>/dev/null
reset; out=$(S --check); chk "check is read-only" '[ $? -eq 0 ] && grep -q "CHECK ONLY" <<<"$out" && ! grep -qE "^(install|pull|uninstall|push)" "$D/dev/adb.log" && [ ! -d "$D/home" ]'
reset; out=$(S); chk "fresh install: key, stock pulled, build args, install" '[ $? -eq 0 ] && grep -q "Done: Settings+ 1.0.0" <<<"$out" && [ -f "$D/home/key.jks" ] && [ "$(stat -c %a "$D/home")" = 700 ] && grep -q -- "--stock .*/original-settings.apk --inputs .*/l11in --out .*/l11build --repo .* --keystore $D/home/key.jks --ks-alias settingsplus --ks-pass file:$D/home/key.pass" "$D/dev/build.args" && [ "$(cat "$D/dev/vc")" = 4000 ]'
chk "permissions: allowed lines applied with app id, others skipped" '[ "$(wc -l < "$D/dev/granted")" = 4 ] && grep -q "whitelist +com.jmgo.setting.clone" "$D/dev/granted" && grep -q "WRITE_SECURE_SETTINGS" "$D/dev/granted" && grep -q "x com.jmgo.setting.clone/a.B" "$D/dev/granted" && grep -q "4 granted, 2 not granted" <<<"$out" && ! grep -q reboot "$D/dev/adb.log"'
chk "original app never uninstalled or replaced" '! grep -q "uninstall com.jmgo.setting.x" "$D/dev/adb.log"'
reset 3999; out=$(S); chk "update in place: backup before install, no uninstall" '[ $? -eq 0 ] && ls "$D"/backups/settings-3999-*.properties >/dev/null 2>&1 && [ "$(grep -n "am broadcast" "$D/dev/adb.log" | head -1 | cut -d: -f1)" -lt "$(grep -n "^install" "$D/dev/adb.log" | cut -d: -f1)" ] && ! grep -q "^uninstall" "$D/dev/adb.log"'
reset 4001; out=$(S); chk "downgrade refused before building" 'grep -q "newer than this folder" <<<"$out" && [ ! -f "$D/dev/build.args" ] && [ "$(installs)" = 0 ]'
reset 3999 other; out=$(echo no | S); chk "other key: stops unless UNINSTALL typed" 'grep -q "stopped, nothing changed" <<<"$out" && ! grep -q "^uninstall" "$D/dev/adb.log" && [ "$(installs)" = 0 ]'
reset 3999 other; out=$(echo UNINSTALL | S); chk "other key + UNINSTALL: backup, uninstall, install, restore" '[ $? -eq 0 ] && grep -q "^uninstall com.jmgo.setting.clone" "$D/dev/adb.log" && grep -q "update.RESTORE" "$D/dev/adb.log" && [ -f "$D/dev/pushed" ]'
reset 3999; out=$(FAKE_NO_RCV=1 S); chk "app without backup receiver: warns, updates in place" 'grep -q "could not export" <<<"$out" && grep -q "Done:" <<<"$out"'
reset; out=$(FAKE_FW=1.1.31.25 S); chk "other firmware refused" 'grep -q "not the supported 1.1.52.6" <<<"$out" && [ "$(installs)" = 0 ]'
reset; out=$(FAKE_FW=1.1.31.25 S --force-firmware); chk "--force-firmware accepted" 'grep -q "Done:" <<<"$out"'
reset; out=$(FAKE_MODEL=XYZ S); chk "other model refused" 'grep -q "supports KD11CN" <<<"$out" && [ "$(installs)" = 0 ]'
reset 4000; out=$(S --backup); chk "--backup" 'ls "$D"/backups/settings-4000-*.properties >/dev/null 2>&1 && [ "$(installs)" = 0 ]'
reset 4000; printf 'meta.package=com.jmgo.setting.clone\np.x/k=b:true\n' > "$D/r.properties"; out=$(S --restore "$D/r.properties")
chk "--restore pushes and applies" 'grep -q "Done" <<<"$out" && cmp -s "$D/r.properties" "$D/dev/pushed" && grep -q "update.RESTORE" "$D/dev/adb.log"'
reset 4000; echo "x=1" > "$D/bad.properties"; out=$(S --restore "$D/bad.properties"); chk "--restore refuses a foreign file" 'grep -q "not a Settings+ backup" <<<"$out" && [ ! -f "$D/dev/pushed" ]'
reset; git init -q "$D/clone" && cp "$ROOT/install-l11.sh" "$D/clone/" && out=$(SETTINGSPLUS_APPDIR="$D/app" "$D/clone/install-l11.sh" 192.0.2.10 --update 2>&1)
chk "--update without a remote fails cleanly before touching the device" 'grep -q "cannot reach the repository" <<<"$out" && [ ! -f "$D/dev/adb.log" ]'
# ---- release mode (default): channel files made by the real release script, served from a local folder
mkinputs(){ mkdir -p "$D/rel" "$D/mk/l11-inputs"; tar -C "$D/mk" -cJf "$D/rel/l11-inputs.tar.xz" l11-inputs; (cd "$D/rel" && sha256sum l11-inputs.tar.xz > l11-inputs.tar.xz.sha256); }
export SETTINGSPLUS_FROM="$D/rel" FAKE_PKG=com.jmgo.setting.clone; mkinputs
mkrel(){ # vc vn channel signer
  mkdir -p "$D/rel"; printf 'apk vc=%s vn=%s signer=%s\n' "$1" "$2" "${4:-proj}" > "$D/rel/SettingsPlus-$2.apk"
  "$ROOT/tools/make_channel_file.sh" "$D/rel/SettingsPlus-$2.apk" "v$2" "$3" --out "$D/rel" >/dev/null; mv "$D/rel/$3.properties" "$D/rel/l11-$3.properties"; mkinputs; }
rm -rf "$D/rel"; mkrel 4001 1.0.1 stable; mkrel 4002 1.0.2-alpha.1 alpha
reset; out=$(R); chk "release: fresh install of the stable channel, no build" '[ $? -eq 0 ] && grep -q "Done: Settings+ 1.0.1" <<<"$out" && [ ! -f "$D/dev/build.args" ] && [ "$(cat "$D/dev/vc")" = 4001 ] && grep -q "Settings+ updates & backup" <<<"$out"'
reset; out=$(R --alpha); chk "release: --alpha installs the alpha channel" 'grep -q "Done: Settings+ 1.0.2-alpha.1" <<<"$out" && [ "$(cat "$D/dev/vc")" = 4002 ]'
# ---- --l11: the patched original settings app, channel files prefixed l11-
rm -rf "$D/rel"; mkrel 4001 1.0.1 stable; mkrel 4002 1.0.2-alpha.1 alpha
reset 4001 proj; out=$(R); chk "release: already up to date, nothing installed" 'grep -q "Already up to date" <<<"$out" && [ "$(installs)" = 0 ]'
reset 4001 proj; out=$(R); chk "release: up to date still grants the permissions (incl. install of packages)" 'grep -q "Done:" <<<"$out" && grep -q "granted" <<<"$out" && [ -s "$D/dev/granted" ]'
grep -q "REQUEST_INSTALL_PACKAGES allow" "$ROOT/l11/permissions.txt" && echo "PASS l11/permissions.txt grants REQUEST_INSTALL_PACKAGES" || { echo "FAIL permissions.txt lacks REQUEST_INSTALL_PACKAGES"; FAILS=$((${FAILS:-0}+1)); }
reset 4000 proj; out=$(R); chk "release: update in place with backup first" 'grep -q "Done:" <<<"$out" && ls "$D"/backups/settings-4000-*.properties >/dev/null 2>&1 && ! grep -q "^uninstall" "$D/dev/adb.log"'
reset 4000 mine; out=$(echo no | R); chk "release over a personal build: asks before uninstalling" 'grep -q "ANOTHER key" <<<"$out" && grep -q "stopped" <<<"$out" && [ "$(installs)" = 0 ]'
reset; sed -i 's/^sha256=.*/sha256='"$(printf '0%.0s' $(seq 64))"'/' "$D/rel/l11-stable.properties"; out=$(R); chk "release: bad SHA-256 refused" 'grep -q "SHA-256 mismatch" <<<"$out" && [ "$(installs)" = 0 ]'
rm -rf "$D/rel"; mkrel 4001 1.0.1 stable; sed -i 's/^tag=.*/tag=v1\/..\/x/' "$D/rel/l11-stable.properties"; reset; out=$(R); chk "release: hostile tag refused" 'grep -q "invalid or missing .tag" <<<"$out" && [ "$(installs)" = 0 ]'
rm -rf "$D/rel"; mkrel 4001 1.0.1 stable proj; printf 'apk vc=4001 vn=1.0.1 signer=evil\n' > "$D/rel/SettingsPlus-1.0.1.apk"; sed -i "s/^size=.*/size=$(wc -c < "$D/rel/SettingsPlus-1.0.1.apk")/; s/^sha256=.*/sha256=$(sha256sum "$D/rel/SettingsPlus-1.0.1.apk" | cut -d' ' -f1)/" "$D/rel/l11-stable.properties"
reset; out=$(R); chk "release: APK signed with another key refused" 'grep -q "not signed with the project key" <<<"$out" && [ "$(installs)" = 0 ]'
out=$("$ROOT/tools/make_channel_file.sh" "$D/rel/SettingsPlus-1.0.1.apk" v9.9.9 stable --out "$D/x" 2>&1); chk "channel script refuses a tag that differs from the APK version" 'grep -q "does not match" <<<"$out"'
SVC=com.jmgo.setting.clone/com.jmgo.setting.recovery.SettingsButtonAccessibilityService
reset; out=$(S); chk "settings key: service enabled on a fresh projector" '[ $? -eq 0 ] && grep -qx "settings put secure enabled_accessibility_services '"'"'$SVC'"'"'" "$D/dev/a11yput" && grep -qx "settings put secure accessibility_enabled 1" "$D/dev/a11yput" && grep -q "settings key of the remote" <<<"$out"'
reset; echo "com.jmgo.hippo/com.jmgo.middleware.service.JmgoKeyAccessibilityService" > "$D/dev/a11y"; out=$(S); chk "settings key: other services kept" '[ $? -eq 0 ] && grep -qx "settings put secure enabled_accessibility_services '"'"'com.jmgo.hippo/com.jmgo.middleware.service.JmgoKeyAccessibilityService:$SVC'"'"'" "$D/dev/a11yput"'
reset; echo "x/y.Z:$SVC" > "$D/dev/a11y"; out=$(S); chk "settings key: already on, list untouched" '[ $? -eq 0 ] && [ ! -f "$D/dev/a11yput" ] && grep -q "already on" <<<"$out"'
reset; echo "x/y.Z;reboot" > "$D/dev/a11y"; out=$(S); chk "settings key: odd list left alone" '[ $? -eq 0 ] && [ ! -f "$D/dev/a11yput" ] && grep -q "not changed" <<<"$out"'
reset; out=$(S --no-settings-key); chk "--no-settings-key leaves accessibility alone" '[ $? -eq 0 ] && [ ! -f "$D/dev/a11yput" ] && grep -q "Open Settings+ from the app list" <<<"$out"'
G="git -c user.name=t -c user.email=t@t.invalid"; mkdir -p "$D/up" && ( cd "$D/up" && git init -q && cp "$ROOT/install-l11.sh" . && $G add . && $G commit -qm r1 && $G tag v1.0.0-l11 && echo "# newer" >> install-l11.sh && $G commit -qam r2 && $G tag v1.0.1-l11 && echo "# untagged" >> install-l11.sh && $G commit -qam r3 && git checkout -q v1.0.0-l11 )
git clone -q "$D/up" "$D/clone2" 2>/dev/null; ( cd "$D/clone2" && git -c advice.detachedHead=false checkout -q v1.0.0-l11 )
mkdir -p "$D/clone2/tools"; touch "$D/clone2/tools/apktool_3.0.3.jar"
reset 3999; out=$("$D/clone2/install-l11.sh" 192.0.2.10 --update 2>&1); chk "--update checks out the newest release tag, then installs" '[ $? -eq 0 ] && grep -q "folder: release v1.0.1-l11" <<<"$out" && grep -q "Done:" <<<"$out" && [ "$(git -C "$D/clone2" describe --tags)" = v1.0.1-l11 ]'
mkdir -p "$D/lone" && cp "$ROOT/install-l11.sh" "$D/lone/"; out=$(env -u SETTINGSPLUS_APPDIR "$D/lone/install-l11.sh" 192.0.2.10 2>&1); chk "script copied alone, no release placeholders: asks for a clone" 'grep -q "from a clone" <<<"$out"'
[ $fail = 0 ] && echo "ALL PASS"; exit $fail
