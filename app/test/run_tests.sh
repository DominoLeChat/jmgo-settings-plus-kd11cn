#!/usr/bin/env bash
# JVM tests of the app: pure logic + the MQTT client against a local Python broker (127.0.0.1 only).
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"; APP="$(cd "$HERE/.." && pwd)"; ROOT="$(cd "$APP/.." && pwd)"
O="$APP/../out/test"; rm -rf "$O"; mkdir -p "$O"
AJ=""; for f in "${ANDROID_JAR:-}" "$ROOT/tools/android-34.jar" /usr/lib/android-sdk/platforms/android-*/android.jar; do [ -n "$f" ] && [ -f "$f" ] && { AJ="$f"; break; }; done
[ -n "$AJ" ] || { echo "android.jar not found (set ANDROID_JAR)" >&2; exit 1; }
# logic (Device, Item only need android.jar stubs at compile time)
javac -nowarn -encoding UTF-8 -cp "$AJ" -d "$O/logic" "$APP/src/org/settingsplus/hw/Device.java" "$APP/src/org/settingsplus/hw/Middleware.java" \
  "$APP/src/org/settingsplus/core/Item.java" "$APP/src/org/settingsplus/core/Page.java" "$APP/src/org/settingsplus/core/Backends.java" \
  "$APP/src/org/settingsplus/extra/VolumeSteps.java" "$APP/src/org/settingsplus/extra/EqProfiles.java" "$HERE/LogicTest.java"
java -cp "$O/logic:$AJ" LogicTest
# air-mouse maths (no Android classes)
javac -nowarn -encoding UTF-8 -d "$O/motion" "$APP/src/org/settingsplus/mouse/Motion.java" "$HERE/MotionTest.java"
java -cp "$O/motion" MotionTest
# "send from phone": QR encoder and local server (127.0.0.1)
javac -nowarn -encoding UTF-8 -d "$O/transfer" "$APP/src/org/settingsplus/transfer/QrCode.java" "$APP/src/org/settingsplus/transfer/Page.java" \
  "$APP/src/org/settingsplus/transfer/TransferServer.java" "$HERE/TransferTest.java"
java -cp "$O/transfer" org.settingsplus.transfer.TransferTest
# Region Guard: DNS, HTTP answers, TCP responder
javac -nowarn -encoding UTF-8 -d "$O/region" "$APP/src/org/settingsplus/region/Packets.java" "$APP/src/org/settingsplus/region/Rules.java" \
  "$APP/src/org/settingsplus/region/Tcp.java" "$HERE/RegionTest.java"
java -cp "$O/region" org.settingsplus.region.RegionTest
# air-mouse native helper, built for this computer (x86_64 Linux only; skipped elsewhere)
if [ "$(uname -sm)" = "Linux x86_64" ] && command -v clang >/dev/null && command -v ld.lld >/dev/null; then
  clang --target=x86_64-linux-none -std=c11 -Wall -Wextra -Werror -Os -ffreestanding -fno-builtin -fno-stack-protector \
    -fno-pic -nostdlib -static -fuse-ld=lld -o "$O/mouse_helper" "$APP/native/mouse_helper.c"
  python3 -I "$HERE/mouse_helper_test.py" "$O/mouse_helper"
else
  echo "SKIP native helper test (needs Linux x86_64 with clang and lld)"
fi
# extras (pure helpers), against the classes of the last app/build.sh run
CLS="$APP/../out/build/classes"
if [ -d "$CLS/org/settingsplus/extra" ]; then
  javac -nowarn -encoding UTF-8 -cp "$CLS:$AJ" -d "$O/extras" "$HERE/ExtrasTest.java"
  java -cp "$O/extras:$CLS:${EXTRA_BOOTCLASSPATH:+$EXTRA_BOOTCLASSPATH:}$AJ" ExtrasTest
  javac -nowarn -encoding UTF-8 -cp "$CLS:$AJ" -d "$O/extras" "$HERE/FirmwareSoundTest.java" "$HERE/KeyboardTest.java"
  java -cp "$O/extras:$CLS:${EXTRA_BOOTCLASSPATH:+$EXTRA_BOOTCLASSPATH:}$AJ" org.settingsplus.extra.FirmwareSoundTest
  java -cp "$O/extras:$CLS:${EXTRA_BOOTCLASSPATH:+$EXTRA_BOOTCLASSPATH:}$AJ" org.settingsplus.ime.KeyboardTest
  javac -nowarn -encoding UTF-8 -cp "$CLS:$AJ" -d "$O/extras" "$HERE/KeyServiceTest.java"
  java -cp "$O/extras:$CLS:${EXTRA_BOOTCLASSPATH:+$EXTRA_BOOTCLASSPATH:}$AJ" org.settingsplus.key.KeyServiceTest
else
  echo "SKIP extras test (run app/build.sh first)"
fi
if [ "$(uname -sm)" = "Linux x86_64" ] && command -v gcc >/dev/null; then
  mkdir -p "$O/audio"
  gcc -shared -fPIC -o "$O/audio/vendor.mediatek.api.mtktvapi-aidl-client.so" "$HERE/audio_bridge_test.c"
  gcc -shared -fPIC -Wall -Wextra -Werror -o "$O/audio/libsettingsplus_audio.so" "$APP/native/audio_bridge.c" -ldl
  LD_LIBRARY_PATH="$O/audio" python3 -I "$HERE/audio_bridge_test.py" "$O/audio/libsettingsplus_audio.so"
else
  echo "SKIP audio bridge test (needs Linux x86_64 with gcc)"
fi
# MQTT client (same test as the original module, run against this app's copy of the client)
mkdir -p "$O/mqtt"
sed 's/^package com.jmgo.setting.mqtt;/package org.settingsplus.mqtt;/' "$ROOT/test/ClientTest.java" > "$O/mqtt/ClientTest.java"
javac -nowarn -d "$O/mqtt" "$APP/src/org/settingsplus/mqtt/MqttClient.java" "$O/mqtt/ClientTest.java"
echo run > "$O/broker.log.ctl"
python3 "$ROOT/test/broker.py" 18831 "$O/broker.log" --auth & BP=$!
sleep 1
set +e; java -cp "$O/mqtt" org.settingsplus.mqtt.ClientTest 18831 | tee "$O/mqtt.out"; set -e
echo stop > "$O/broker.log.ctl"; wait $BP || true
grep -q "ALL PASS" "$O/mqtt.out" && echo "MQTT client: ALL PASS" || { echo "MQTT client: FAILED"; exit 1; }
