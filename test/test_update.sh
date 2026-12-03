#!/usr/bin/env bash
# Offline test of update.sh with a fake `adb` and a local release folder (no device, no network).
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"; mkdir -p "$ROOT/out"; D="$(mktemp -d "$ROOT/out/tu.XXXX")"; trap 'rm -rf "$D"' EXIT
mkdir -p "$D/bin" "$D/rel" "$D/dev"
cat > "$D/bin/adb" <<'FAKE'
#!/usr/bin/env bash
[ "$1" = "-s" ] && shift 2
S="$FAKE_STATE"; echo "$*" >> "$S/adb.log"
case "$1" in
 connect) echo "connected to $2";;
 install) cat "$S/next_vc" > "$S/vc"; echo Success;;
 pull) [ -f "$S/backup" ] && cp "$S/backup" "$3";;
 push) cp "$2" "$S/pushed";;
 shell) case "$2 $3" in
   "getprop ro.product.model") echo "${FAKE_MODEL:-KD11CN}";;
   "getprop ro.system_ext.build.version.incremental") echo "${FAKE_FW:-1.1.52.6}";;
   "dumpsys package") [ -s "$S/vc" ] && echo "    versionCode=$(cat "$S/vc") minSdk=21 targetSdk=28";;
   "am broadcast") if [ -n "${FAKE_NO_RCV:-}" ]; then echo "Broadcast completed: result=0"; else
        printf 'meta.package=com.jmgo.setting.clone\nmeta.versionCode=3862\n' > "$S/backup"
        echo 'Broadcast completed: result=0, data="OK 12 values; /sdcard/x"'; fi;;
   "am force-stop") ;;
   *) echo "UNEXPECTED adb $*" >&2; exit 9;; esac;;
 *) echo "UNEXPECTED adb $*" >&2; exit 9;;
esac
FAKE
chmod +x "$D/bin/adb"; export PATH="$D/bin:$PATH" FAKE_STATE="$D/dev" SETTINGSPLUS_BACKUPS="$D/backups"
head -c 4096 /dev/urandom > "$D/rel/JMGO-SettingsPlus-1.0.0.apk"
SHA=$(sha256sum "$D/rel/JMGO-SettingsPlus-1.0.0.apk" | cut -d' ' -f1)
mk(){ printf 'format=1\npackage=com.jmgo.setting.clone\nversionCode=%s\nversionName=1.0.0\napk=JMGO-SettingsPlus-1.0.0.apk\nsize=%s\nsha256=%s\nsignerSha256=%s\nminFirmware=1.1.52.6\n' "$1" "${2:-4096}" "${3:-$SHA}" "$(printf 'a%.0s' $(seq 64))" > "$D/rel/update.properties"; }
reset(){ rm -f "$D/dev/"*; echo "${1:-3862}" > "$D/dev/vc"; echo 3863 > "$D/dev/next_vc"; }
fail=0; chk(){ if eval "$2"; then echo "PASS $1"; else echo "FAIL $1"; echo "$out" | tail -5; fail=1; fi; }
U(){ "$ROOT/update.sh" 192.0.2.10 --from "$D/rel/" "$@" 2>&1; }

reset; mk 3863; out=$(U --check); chk "check: update available" '[ $? -eq 0 ] && grep -q "Update available" <<<"$out" && ! grep -q "^install" "$D/dev/adb.log"'
reset 3863; mk 3863; out=$(U); chk "same version: up to date, nothing installed" 'grep -q "Already up to date" <<<"$out" && ! grep -q "^install" "$D/dev/adb.log"'
reset; mk 3863; out=$(U --yes); chk "update: backup pulled then install" '[ $? -eq 0 ] && grep -q "Done: Settings+ 1.0.0" <<<"$out" && ls "$D"/backups/settings-3862-*.properties >/dev/null 2>&1 && [ "$(grep -n "am broadcast" "$D/dev/adb.log" | cut -d: -f1)" -lt "$(grep -n "^install" "$D/dev/adb.log" | cut -d: -f1)" ]'
reset; mk 3863 4096 "$(printf '0%.0s' $(seq 64))"; out=$(U --yes); chk "bad SHA-256 refused" 'grep -q "SHA-256 mismatch" <<<"$out" && ! grep -q "^install" "$D/dev/adb.log"'
reset; mk 3863 4095; out=$(U --yes); chk "bad size refused" 'grep -q "size mismatch" <<<"$out" && ! grep -q "^install" "$D/dev/adb.log"'
reset; mk 3863; out=$(FAKE_FW=1.1.31.25 U --yes); chk "old firmware refused" 'grep -q "older than 1.1.52.6" <<<"$out" && ! grep -q "^install" "$D/dev/adb.log"'
reset; mk 3863; out=$(FAKE_MODEL=XYZ U --yes); chk "wrong model refused" 'grep -q "supports KD11CN only" <<<"$out"'
reset; mk 3863; sed -i 's/^apk=.*/apk=..\/x.apk/' "$D/rel/update.properties"; out=$(U --yes); chk "path traversal in manifest refused" 'grep -q "invalid or missing .apk" <<<"$out"'
reset; mk 3863; out=$(FAKE_NO_RCV=1 U --yes); chk "old app without backup receiver: warns, still updates in place" 'grep -q "cannot export" <<<"$out" && grep -q "Done:" <<<"$out"'
reset; mk 3863; out=$(echo n | U); chk "install needs confirmation" 'grep -q "aborted" <<<"$out" && ! grep -q "^install" "$D/dev/adb.log"'
reset; printf 'meta.package=com.jmgo.setting.clone\np.x/k=b:true\n' > "$D/r.properties"; out=$("$ROOT/update.sh" 192.0.2.10 --restore "$D/r.properties" 2>&1)
chk "restore pushes and applies" 'grep -q "Done" <<<"$out" && cmp -s "$D/r.properties" "$D/dev/pushed" && grep -q "update.RESTORE" "$D/dev/adb.log"'
reset; echo "x=1" > "$D/bad.properties"; out=$("$ROOT/update.sh" 192.0.2.10 --restore "$D/bad.properties" 2>&1); chk "restore refuses foreign file" 'grep -q "not a Settings+ backup" <<<"$out" && [ ! -f "$D/dev/pushed" ]'
reset; out=$(SETTINGSPLUS_REPO=none "$ROOT/update.sh" 192.0.2.10 --check 2>&1); chk "no release source configured" 'grep -q "no release source" <<<"$out"'
# make_update_manifest.sh with fake aapt/apksigner, then the manifest it writes must be accepted by update.sh
cat > "$D/bin/aapt" <<'F'
#!/usr/bin/env bash
echo "package: name='com.jmgo.setting.clone' versionCode='3864' versionName='1.0.1' platformBuildVersionName='9'"
F
cat > "$D/bin/apksigner" <<'F'
#!/usr/bin/env bash
[ "$1" = verify ] && [ "${2:-}" = --print-certs ] && echo "Signer #1 certificate SHA-256 digest: $(printf 'b%.0s' $(seq 64))"; exit 0
F
chmod +x "$D/bin/aapt" "$D/bin/apksigner"; mkdir -p "$D/rel2"; cp "$D/rel/JMGO-SettingsPlus-1.0.0.apk" "$D/rel2/build.apk"
out=$("$ROOT/scripts/make_update_manifest.sh" "$D/rel2/build.apk" 2>&1); chk "manifest generated" '[ $? -eq 0 ] && [ -f "$D/rel2/JMGO-SettingsPlus-1.0.1.apk" ] && grep -q "^versionCode=3864$" "$D/rel2/update.properties" && ! grep -q "^notes=" "$D/rel2/update.properties"'
reset; echo 3864 > "$D/dev/next_vc"; out=$("$ROOT/update.sh" 192.0.2.10 --from "$D/rel2/" --check 2>&1); chk "generated manifest accepted by update.sh" 'grep -q "latest release: 1.0.1 (versionCode 3864)" <<<"$out"'
[ $fail = 0 ] && echo "ALL PASS"; exit $fail
