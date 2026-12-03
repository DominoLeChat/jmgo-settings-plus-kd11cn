#!/usr/bin/env bash
# JVM tests of the updater's pure-Java classes (manifest, versions, backup format, HTTPS-only download)
# against a throw-away local HTTP server on 127.0.0.1. Optional: ANDROID_JAR=<android.jar or android-all.jar>
# also compiles the Android classes (type check only, nothing runs).
set -euo pipefail
M="$(cd "$(dirname "$0")/.." && pwd)"; S="$M/src/java/com/jmgo/setting/update"
ROOT="$(cd "$M/../.." && pwd)"; mkdir -p "$ROOT/out"; O="$(mktemp -d "$ROOT/out/upd.XXXX")"; trap 'kill ${HP:-} 2>/dev/null; rm -rf "$O"' EXIT
javac -encoding UTF-8 -source 8 -target 8 -Xlint:-options -d "$O/cls" \
  "$S/UpdateConfig.java" "$S/Versions.java" "$S/Hashing.java" "$S/UpdateInfo.java" "$S/HttpFetch.java" "$S/BackupCodec.java" "$M/test/UpdateTest.java"
if [ -n "${ANDROID_JAR:-}" ]; then
  javac -encoding UTF-8 -source 8 -target 8 -Xlint:-options -nowarn -cp "$ANDROID_JAR" -d "$O/acls" $(find "$M/src/java" -name '*.java') && echo "PASS android classes compile against $(basename "$ANDROID_JAR")"
fi
mkdir -p "$O/www"; PORT=$((20000 + RANDOM % 20000))
python3 -m http.server "$PORT" --bind 127.0.0.1 --directory "$O/www" >/dev/null 2>&1 & HP=$!
for _ in $(seq 50); do (exec 3<>/dev/tcp/127.0.0.1/$PORT) 2>/dev/null && break; sleep 0.1; done
# The JVM may be configured with a proxy for the sandbox; loopback must stay direct.
java -Dhttp.proxyHost= -Dhttp.nonProxyHosts='127.0.0.1|localhost' -cp "$O/cls" com.jmgo.setting.update.UpdateTest "$PORT" "$O/www"
