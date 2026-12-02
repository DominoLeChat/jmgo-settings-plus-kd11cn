#!/usr/bin/env bash
# Offline test of install.sh with a fake `adb` (no device). Checks: dry-run, wrong model, wrong firmware.
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"; mkdir -p "$ROOT/out"; D="$(mktemp -d "$ROOT/out/t.XXXX")"   # not /tmp: it may be mounted noexec; trap 'rm -rf "$D"' EXIT
cat > "$D/adb" <<'FAKE'
#!/usr/bin/env bash
[ "$1" = "-s" ] && shift 2
case "$1 $2" in
 "connect "*) echo "connected to $2";;
 "shell getprop") case "$3" in ro.product.model) echo "${FAKE_MODEL:-KD11CN}";; ro.system_ext.build.version.incremental) echo "${FAKE_FW:-1.1.52.6}";; esac;;
 "shell pm") echo "package:/system_ext/app/JmGOSetting_OS8.0/JmGOSetting_OS8.0.apk";;
 *) echo "UNEXPECTED adb $*" >&2; exit 9;;
esac
FAKE
chmod +x "$D/adb"; export PATH="$D:$PATH"; fail=0
chk(){ if eval "$2"; then echo "PASS $1"; else echo "FAIL $1"; fail=1; fi; }
out=$("$ROOT/install.sh" 192.0.2.10 --dry-run 2>&1); chk "dry-run ok" '[ $? -eq 0 ] && grep -q "DRY RUN" <<<"$out" && ! grep -q UNEXPECTED <<<"$out"'
out=$(FAKE_MODEL=XYZ "$ROOT/install.sh" 192.0.2.10 --dry-run 2>&1); chk "wrong model refused" 'grep -q "targets KD11CN only" <<<"$out"'
out=$(FAKE_FW=1.1.31.25 "$ROOT/install.sh" 192.0.2.10 --dry-run 2>&1); chk "wrong firmware refused" 'grep -q "supported" <<<"$out"'
out=$(FAKE_FW=1.1.31.25 "$ROOT/install.sh" 192.0.2.10 5556 --dry-run --force-firmware 2>&1); chk "forced firmware + custom port" 'grep -q "DRY RUN" <<<"$out"'
[ $fail = 0 ] && echo "ALL PASS"; exit $fail
