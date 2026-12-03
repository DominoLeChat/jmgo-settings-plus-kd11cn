#!/usr/bin/env bash
# Offline test of settingsplus.sh: fake adb, fake app build, fake keytool/apksigner/zipalign (no device, no network).
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"; mkdir -p "$ROOT/out"; D="$(mktemp -d "$ROOT/out/ts.XXXX")"; trap 'rm -rf "$D"' EXIT
mkdir -p "$D/bin" "$D/dev" "$D/app"
cat > "$D/bin/adb" <<'FAKE'
#!/usr/bin/env bash
[ "$1" = "-s" ] && shift 2
S="$FAKE_STATE"; echo "$*" >> "$S/adb.log"
case "$1" in
 connect) echo "connected to $2";;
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
        printf 'meta.package=org.settingsplus.kd11cn\nmeta.versionCode=3\n' > "$S/backup"
        echo 'Broadcast completed: result=0, data="OK 12 values; /sdcard/x"'; fi;;
   "am force-stop") ;;
   "pm grant"*|"appops set"*|"settings put"*|"dumpsys deviceidle"*) echo "$2 $3 $4 $5 $6" >> "$S/granted";;
   *) echo "UNEXPECTED adb $*" >&2; exit 9;; esac;;
 *) echo "UNEXPECTED adb $*" >&2; exit 9;;
esac
FAKE
cat > "$D/app/build.sh" <<'FAKE'
#!/usr/bin/env bash
echo "$*" > "$FAKE_STATE/build.args"; out=""; while [ $# -gt 0 ]; do [ "$1" = --out ] && out="$2"; shift; done
read -r n c < "$(dirname "$0")/VERSION"; printf 'apk vc=%s signer=%s\n' "$c" "${FAKE_SIGNER:-mine}" > "$out/SettingsPlus-$n.apk"
FAKE
cat > "$D/bin/apksigner" <<'FAKE'
#!/usr/bin/env bash
echo "Signer #1 certificate SHA-256 digest: $(grep -o 'signer=[a-z]*' "${@: -1}" | cut -d= -f2)"
FAKE
printf '#!/usr/bin/env bash\nwhile [ $# -gt 0 ]; do [ "$1" = -keystore ] && echo key > "$2"; shift; done\n' > "$D/bin/keytool"
printf '#!/usr/bin/env bash\nexit 0\n' > "$D/bin/zipalign"; printf '#!/usr/bin/env bash\nexit 0\n' > "$D/bin/javac"
chmod +x "$D/bin/"* "$D/app/build.sh"
printf '# comment\npm grant {pkg} android.permission.WRITE_SECURE_SETTINGS\nappops set {pkg} SYSTEM_ALERT_WINDOW allow\nsettings put secure x {pkg}/a.B\ndumpsys deviceidle whitelist +{pkg}\nrm -rf /sdcard\npm grant {pkg} x;reboot\n' > "$D/app/permissions.txt"
export PATH="$D/bin:$PATH" FAKE_STATE="$D/dev" SETTINGSPLUS_APPDIR="$D/app" SETTINGSPLUS_HOME="$D/home" SETTINGSPLUS_BACKUPS="$D/backups"
reset(){ rm -rf "$D/dev/"* "$D/backups"; [ -n "${1:-}" ] && { echo "$1" > "$D/dev/vc"; printf 'apk vc=%s signer=%s\n' "$1" "${2:-mine}" > "$D/dev/installed.apk"; }; echo "1.0.0 ${VC:-4000}" > "$D/app/VERSION"; }
fail=0; chk(){ if eval "$2"; then echo "PASS $1"; else echo "FAIL $1"; echo "$out" | tail -6; fail=1; fi; }
S(){ "$ROOT/settingsplus.sh" 192.0.2.10 "$@" 2>&1; }
installs(){ grep -c '^install' "$D/dev/adb.log"; }

reset; out=$(S --check); chk "check is read-only" '[ $? -eq 0 ] && grep -q "CHECK ONLY" <<<"$out" && ! grep -qE "^(install|pull|uninstall|push)" "$D/dev/adb.log" && [ ! -d "$D/home" ]'
reset; out=$(S); chk "fresh install: key, stock pulled, build args, install" '[ $? -eq 0 ] && grep -q "Done: Settings+ 1.0.0" <<<"$out" && [ -f "$D/home/key.jks" ] && [ "$(stat -c %a "$D/home")" = 700 ] && grep -q -- "--stock .*/original-settings.apk --keystore $D/home/key.jks --ks-alias settingsplus --ks-pass file:$D/home/key.pass --app-id org.settingsplus.kd11cn" "$D/dev/build.args" && [ "$(cat "$D/dev/vc")" = 4000 ]'
chk "permissions: allowed lines applied with app id, others skipped" '[ "$(wc -l < "$D/dev/granted")" = 4 ] && grep -q "whitelist +org.settingsplus.kd11cn" "$D/dev/granted" && grep -q "WRITE_SECURE_SETTINGS" "$D/dev/granted" && grep -q "x org.settingsplus.kd11cn/a.B" "$D/dev/granted" && grep -q "4 granted, 2 not granted" <<<"$out" && ! grep -q reboot "$D/dev/adb.log"'
chk "original app never uninstalled or replaced" '! grep -q "uninstall com.jmgo.setting.x" "$D/dev/adb.log"'
reset 3999; out=$(S); chk "update in place: backup before install, no uninstall" '[ $? -eq 0 ] && ls "$D"/backups/settings-3999-*.properties >/dev/null 2>&1 && [ "$(grep -n "am broadcast" "$D/dev/adb.log" | head -1 | cut -d: -f1)" -lt "$(grep -n "^install" "$D/dev/adb.log" | cut -d: -f1)" ] && ! grep -q "^uninstall" "$D/dev/adb.log"'
reset 4001; out=$(S); chk "downgrade refused before building" 'grep -q "newer than this folder" <<<"$out" && [ ! -f "$D/dev/build.args" ] && [ "$(installs)" = 0 ]'
reset 3999 other; out=$(echo no | S); chk "other key: stops unless UNINSTALL typed" 'grep -q "stopped, nothing changed" <<<"$out" && ! grep -q "^uninstall" "$D/dev/adb.log" && [ "$(installs)" = 0 ]'
reset 3999 other; out=$(echo UNINSTALL | S); chk "other key + UNINSTALL: backup, uninstall, install, restore" '[ $? -eq 0 ] && grep -q "^uninstall org.settingsplus.kd11cn" "$D/dev/adb.log" && grep -q "update.RESTORE" "$D/dev/adb.log" && [ -f "$D/dev/pushed" ]'
reset 3999; out=$(FAKE_NO_RCV=1 S); chk "app without backup receiver: warns, updates in place" 'grep -q "could not export" <<<"$out" && grep -q "Done:" <<<"$out"'
reset; out=$(FAKE_FW=1.1.31.25 S); chk "other firmware refused" 'grep -q "not the supported 1.1.52.6" <<<"$out" && [ "$(installs)" = 0 ]'
reset; out=$(FAKE_FW=1.1.31.25 S --force-firmware); chk "--force-firmware accepted" 'grep -q "Done:" <<<"$out"'
reset; out=$(FAKE_MODEL=XYZ S); chk "other model refused" 'grep -q "supports KD11CN" <<<"$out" && [ "$(installs)" = 0 ]'
reset 4000; out=$(S --backup); chk "--backup" 'ls "$D"/backups/settings-4000-*.properties >/dev/null 2>&1 && [ "$(installs)" = 0 ]'
reset 4000; printf 'meta.package=org.settingsplus.kd11cn\np.x/k=b:true\n' > "$D/r.properties"; out=$(S --restore "$D/r.properties")
chk "--restore pushes and applies" 'grep -q "Done" <<<"$out" && cmp -s "$D/r.properties" "$D/dev/pushed" && grep -q "update.RESTORE" "$D/dev/adb.log"'
reset 4000; echo "x=1" > "$D/bad.properties"; out=$(S --restore "$D/bad.properties"); chk "--restore refuses a foreign file" 'grep -q "not a Settings+ backup" <<<"$out" && [ ! -f "$D/dev/pushed" ]'
reset; git init -q "$D/clone" && cp "$ROOT/settingsplus.sh" "$D/clone/" && out=$(SETTINGSPLUS_APPDIR="$D/app" "$D/clone/settingsplus.sh" 192.0.2.10 --update 2>&1)
chk "--update without a remote fails cleanly before touching the device" 'grep -q "cannot reach the repository" <<<"$out" && [ ! -f "$D/dev/adb.log" ]'
G="git -c user.name=t -c user.email=t@t.invalid"; mkdir -p "$D/up" && ( cd "$D/up" && git init -q && cp "$ROOT/settingsplus.sh" . && $G add . && $G commit -qm r1 && $G tag v1.0.0 && echo "# newer" >> settingsplus.sh && $G commit -qam r2 && $G tag v1.0.1 && echo "# untagged" >> settingsplus.sh && $G commit -qam r3 && git checkout -q v1.0.0 )
git clone -q "$D/up" "$D/clone2" 2>/dev/null; ( cd "$D/clone2" && git -c advice.detachedHead=false checkout -q v1.0.0 )
reset 3999; out=$("$D/clone2/settingsplus.sh" 192.0.2.10 --update 2>&1); chk "--update checks out the newest release tag, then installs" '[ $? -eq 0 ] && grep -q "source: release v1.0.1" <<<"$out" && grep -q "Done:" <<<"$out" && [ "$(git -C "$D/clone2" describe --tags)" = v1.0.1 ]'
[ $fail = 0 ] && echo "ALL PASS"; exit $fail
