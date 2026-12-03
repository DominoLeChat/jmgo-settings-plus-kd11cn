#!/usr/bin/env bash
# JVM test of the MQTT 3.1.1 client against a tiny local Python broker (127.0.0.1 only, throw-away credentials).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"; T="$ROOT/test"; O="${TMPDIR:-/tmp}/jmgo-mqtt-test"
. "$ROOT/tools/jdk17.sh"; pin_jdk17
rm -rf "$O" && mkdir -p "$O"
javac -d "$O" "$ROOT/l11/src/java/com/jmgo/setting/mqtt/MqttClient.java" "$T/ClientTest.java"
echo run > "$O/broker.log.ctl"
python3 "$T/broker.py" 18830 "$O/broker.log" --auth & BP=$!
sleep 1
java -cp "$O" com.jmgo.setting.mqtt.ClientTest 18830 || true
echo stop > "$O/broker.log.ctl"; wait $BP || true
echo "--- broker log"; cat "$O/broker.log"
