#!/usr/bin/env bash
# Light setup (< 5 min): JDK 17 (required, see tools/jdk17.sh), Android build tools, apktool, r8, android.jar.
# Network domains needed (allow-list for Claude Code on the web / CI):
#   deb.debian.org  (or archive.ubuntu.com)  - apt packages
#   github.com, objects.githubusercontent.com, release-assets.githubusercontent.com - apktool jar
#   dl.google.com                            - android.jar (platform-34) and r8 (Google Maven mirror)
#   maven.google.com                         - r8 (fallback)
set -euo pipefail
cd "$(dirname "$0")"; T=tools; mkdir -p "$T/dl"
APKTOOL_SHA=dbf930b076c6b9be08d57c449cacefc3bdd6b71ebd59b3066fc0e1f5b14f9423
R8_SHA=ab1379835c7d3e5f21f80347c3c81e2f762e0b9b02748ae5232c3afa14adf702
PLAT_SHA=16fdb74c55e59ae3ef52def135aec713508467bd56d7dabcd8c9be31fa8b20f3
ANDROID_JAR_SHA=6cea1df3efb77103ac3e2beb9bf4718964b0e0869ab16d39d29d5cbae1c147ad
SUDO=""; [ "$(id -u)" -ne 0 ] && SUDO="sudo"
. "$T/jdk17.sh"
# JDK 17 is checked by its version, not by "some javac exists": a preinstalled JDK 21 must not be accepted.
if ! jdk17_find >/dev/null || ! command -v zipalign >/dev/null || ! command -v apksigner >/dev/null; then
  $SUDO apt-get update -qq
  $SUDO apt-get install -y --no-install-recommends openjdk-17-jdk-headless zipalign apksigner aapt zip unzip xz-utils git curl python3 ca-certificates openssl
fi
jdk17_install          # make JDK 17 the system default (update-alternatives java/javac/jar)
pin_jdk17              # stops with a clear message if java/javac are not 17
get(){ # url file sha256
  if [ ! -f "$2" ] || ! echo "$3  $2" | sha256sum -c --status; then
    curl -fL --retry 3 -o "$2" "$1"; echo "$3  $2" | sha256sum -c --status || { echo "SHA-256 mismatch: $2" >&2; exit 1; }
  fi; }
get https://github.com/iBotPeaches/Apktool/releases/download/v3.0.3/apktool_3.0.3.jar "$T/apktool_3.0.3.jar" $APKTOOL_SHA
get https://dl.google.com/android/maven2/com/android/tools/r8/8.0.40/r8-8.0.40.jar "$T/r8-8.0.40.jar" $R8_SHA
if [ ! -f "$T/android-34.jar" ] || ! echo "$ANDROID_JAR_SHA  $T/android-34.jar" | sha256sum -c --status; then
  get https://dl.google.com/android/repository/platform-34-ext7_r03.zip "$T/dl/platform-34-ext7_r03.zip" $PLAT_SHA
  unzip -p "$T/dl/platform-34-ext7_r03.zip" android-34/android.jar > "$T/android-34.jar"
  echo "$ANDROID_JAR_SHA  $T/android-34.jar" | sha256sum -c --status || { echo "android.jar mismatch" >&2; exit 1; }
fi
echo "OK: tools ready in $T/ (JDK 17 at $JAVA_HOME, zipalign, apksigner, apktool, r8, android.jar)"
