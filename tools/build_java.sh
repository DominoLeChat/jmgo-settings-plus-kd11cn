#!/usr/bin/env bash
# javac (Java 8 target) -> d8 -> $1/classes.dex   (usage: build_java.sh OUT_DIR)
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"; T="$ROOT/tools"; OUT="$1"
. "$T/jdk17.sh"; JDK17_QUIET=1 pin_jdk17
rm -rf "$OUT/cls" "$OUT/dex"; mkdir -p "$OUT/cls" "$OUT/dex"
javac -encoding UTF-8 -source 8 -target 8 -Xlint:-options -cp "$T/android-34.jar" -d "$OUT/cls" $(find "$ROOT/l11/src/java" ${SETTINGSPLUS_EXTRA_SRC:-} -name '*.java')
(cd "$OUT/cls" && jar cf ../app.jar .)
java -cp "$T/r8-8.0.40.jar" com.android.tools.r8.D8 --release --min-api 21 --lib "$T/android-34.jar" --output "$OUT/dex" "$OUT/app.jar"
