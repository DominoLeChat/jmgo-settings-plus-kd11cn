#!/usr/bin/env bash
# Builds the Settings+ APK from source. No Gradle, no vendor files, no network.
#
#   ./app/build.sh [--out DIR] [--app-id ID] [--keystore FILE --ks-alias NAME [--ks-pass env:VAR|file:PATH]]
#                  [--stock ORIGINAL_SETTINGS.apk] [--no-update-module]
#
# --stock is optional: the app contains no vendor file and needs nothing from the original settings APK.
# When given, the build only checks that it is the projector's original settings app and records its version
# in <out>/stock-info.txt. After installing, apply app/permissions.txt (one `adb shell` command per line).
#
# Needs: JDK 17 (javac), aapt2, an android.jar (API >= 28; or set EXTRA_BOOTCLASSPATH), a dexer (d8 from r8.jar, or dx), zipalign, apksigner;
# optional: clang + lld for the air-mouse helper (app/native).
# ./setup.sh installs them; on Debian/Ubuntu `apt install android-sdk-platform-23 dalvik-exchange aapt zipalign apksigner`
# is enough. Signing: pass --keystore (release). Without it a local test key is created in app/keys/ (git-ignored)
# and a warning is printed: an APK signed with another key cannot update yours without an uninstall.
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/.." && pwd)"
OUT="$ROOT/out"; APP_ID="org.settingsplus.kd11cn"; KEYSTORE=""; KS_ALIAS="settingsplus"; UPDATE_MODULE=1; STOCK=""; KS_PASS_ARG=""
while [ $# -gt 0 ]; do
  case "$1" in
    --out) OUT="$2"; shift 2;;
    --app-id) APP_ID="$2"; shift 2;;
    --keystore) KEYSTORE="$2"; shift 2;;
    --ks-alias) KS_ALIAS="$2"; shift 2;;
    --ks-pass) KS_PASS_ARG="$2"; shift 2;;
    --stock) STOCK="$2"; shift 2;;
    --no-update-module) UPDATE_MODULE=0; shift;;
    -h|--help) sed -n '2,14p' "$0"; exit 0;;
    *) echo "unknown option $1" >&2; exit 2;;
  esac
done
read -r VERSION_NAME VERSION_CODE < "$HERE/VERSION"

# ---- tools -------------------------------------------------------------------------------------------
find_first() { for f in "$@"; do [ -n "$f" ] && [ -e "$f" ] && { echo "$f"; return 0; }; done; return 1; }
JAVAC="$(find_first "${JAVA_HOME:-}/bin/javac" /usr/lib/jvm/java-17-openjdk-*/bin/javac "$(command -v javac || true)")" || { echo "javac not found" >&2; exit 1; }
JAVA="$(dirname "$JAVAC")/java"
ANDROID_JAR="$(find_first "${ANDROID_JAR:-}" "$ROOT/tools/android-34.jar" /usr/lib/android-sdk/platforms/android-*/android.jar)" || { echo "android.jar not found (set ANDROID_JAR)" >&2; exit 1; }
AAPT2="$(find_first "${AAPT2:-}" "$(command -v aapt2 || true)" /usr/lib/android-sdk/build-tools/*/aapt2)" || { echo "aapt2 not found" >&2; exit 1; }
R8_JAR="$(find_first "${R8_JAR:-}" "$ROOT/tools/r8-8.0.40.jar" || true)"
DX="$(find_first "$(command -v dx || true)" /usr/lib/android-sdk/build-tools/*/dx "$(command -v dalvik-exchange || true)" || true)"
ZIPALIGN="$(command -v zipalign)"; APKSIGNER="$(command -v apksigner)"
echo "javac:   $JAVAC"; echo "android: $ANDROID_JAR"; echo "aapt2:   $AAPT2"; echo "dexer:   ${R8_JAR:-$DX}"

# ---- optional: identify the original settings APK (nothing is copied from it) ---------------------------
if [ -n "$STOCK" ]; then
  [ -f "$STOCK" ] || { echo "--stock: file not found: $STOCK" >&2; exit 1; }
  BADGE="$("$AAPT2" dump badging "$STOCK" 2>/dev/null | head -1 || true)"
  case "$BADGE" in
    *"name='com.jmgo.setting.x'"*) ;;
    *) echo "--stock: not the original JMGO settings app (com.jmgo.setting.x): $STOCK" >&2; exit 1;;
  esac
  mkdir -p "$OUT"
  { echo "$BADGE"; echo "sha256=$(sha256sum "$STOCK" | cut -d' ' -f1)"; } > "$OUT/stock-info.txt"
  echo "stock:   $(echo "$BADGE" | grep -o "versionName='[^']*'")"
fi

# ---- work dir (must allow exec: aapt2 extracts nothing, but keep it out of /tmp anyway) ---------------
W="$OUT/build"; rm -rf "$W"; mkdir -p "$W/res" "$W/gen" "$W/classes" "$W/dex"

# ---- sources -----------------------------------------------------------------------------------------
MANIFEST="$W/AndroidManifest.xml"; cp "$HERE/AndroidManifest.xml" "$MANIFEST"
SRC_DIRS=("$HERE/src")
MODULE="$ROOT/modules/update"
if [ "$UPDATE_MODULE" = 1 ] && [ -d "$MODULE/src/java" ]; then
  echo "update module: included ($MODULE)"
  SRC_DIRS+=("$MODULE/src/java")
  # The module ships its own manifest fragments; permissions already declared by the app are not repeated.
  python3 -I - "$MANIFEST" "$MODULE/manifest-permissions.xml" "$MODULE/manifest-components.xml" <<'PY'
import sys, os
p, perms, comps = sys.argv[1:4]
s = open(p).read()
def frag(f):
    return open(f).read().strip() if os.path.isfile(f) else ""
keep = [l for l in frag(perms).splitlines() if l.strip() and l.strip() not in s]
s = s.replace('<!-- UPDATE_MODULE_PERMISSIONS -->', "\n    ".join(l.strip() for l in keep))
s = s.replace('<!-- UPDATE_MODULE_COMPONENTS -->', frag(comps))
open(p, 'w').write(s)
PY
else
  echo "update module: not included"
fi

# ---- resources ---------------------------------------------------------------------------------------
"$AAPT2" compile --dir "$HERE/res" -o "$W/res/compiled.zip"
# AAPT_ANDROID_JAR: optional framework jar for resources only (e.g. a newer one when ANDROID_JAR is old)
"$AAPT2" link -o "$W/base.apk" -I "${AAPT_ANDROID_JAR:-$ANDROID_JAR}" --manifest "$MANIFEST" --java "$W/gen" \
  --min-sdk-version 21 --target-sdk-version 28 --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  --rename-manifest-package "$APP_ID" --auto-add-overlay "$W/res/compiled.zip"

# ---- java --------------------------------------------------------------------------------------------
find "$W/gen" "${SRC_DIRS[@]}" -name '*.java' > "$W/sources.txt"
# EXTRA_BOOTCLASSPATH: optional newer API stubs placed before android.jar (e.g. when only an old android.jar is available)
"$JAVAC" -nowarn -encoding UTF-8 -source 8 -target 8 -Xlint:-options -bootclasspath "${EXTRA_BOOTCLASSPATH:+$EXTRA_BOOTCLASSPATH:}$ANDROID_JAR" \
  -d "$W/classes" @"$W/sources.txt"

# ---- dex ---------------------------------------------------------------------------------------------
if [ -n "$R8_JAR" ]; then
  find "$W/classes" -name '*.class' > "$W/classes.txt"
  "$JAVA" -cp "$R8_JAR" com.android.tools.r8.D8 --release --min-api 21 --lib "$ANDROID_JAR" --output "$W/dex" @"$W/classes.txt"
elif [ -n "$DX" ]; then
  "$DX" --dex --min-sdk-version=21 --output="$W/dex/classes.dex" "$W/classes"
else
  echo "no dexer found (r8.jar or dx)" >&2; exit 1
fi

# ---- native air-mouse helper (optional) --------------------------------------------------------------
# app/native/mouse_helper.c has no libc and no NDK dependency: any clang with lld builds it. Without them the
# APK is built anyway and the air mouse uses its own drawn pointer instead of the system mouse pointer.
CLANG="$(command -v clang || true)"
if [ -n "$CLANG" ] && command -v ld.lld >/dev/null; then
  mkdir -p "$W/native/lib/arm64-v8a"
  "$CLANG" --target=aarch64-linux-none -std=c11 -Wall -Wextra -Werror -Os -ffreestanding -fno-builtin -fno-stack-protector \
    -fno-pic -nostdlib -static -fuse-ld=lld -Wl,--build-id=none -s \
    -o "$W/native/lib/arm64-v8a/libsettingsplus_mouse.so" "$HERE/native/mouse_helper.c"
  echo "native:  air-mouse helper built"
  # Dialogue enhancer bridge (JNI, dynamic): linked against a stub libdl.so that only names dlopen/dlsym.
  mkdir -p "$W/native/stub"
  printf 'void *dlopen(const char *f, int m) { (void) f; (void) m; return 0; }\nvoid *dlsym(void *h, const char *n) { (void) h; (void) n; return 0; }\n' > "$W/native/stub/dl.c"
  "$CLANG" --target=aarch64-linux-android -nostdlib -shared -fPIC -fuse-ld=lld -Wl,-soname,libdl.so \
    -o "$W/native/stub/libdl.so" "$W/native/stub/dl.c"
  "$CLANG" --target=aarch64-linux-android -std=c11 -Wall -Wextra -Werror -Os -ffreestanding -fno-builtin -fno-stack-protector \
    -fPIC -nostdlib -shared -fuse-ld=lld -Wl,--build-id=none -Wl,-z,noexecstack -Wl,--no-undefined -s \
    -Wl,-soname,libsettingsplus_audio.so -L"$W/native/stub" -ldl \
    -o "$W/native/lib/arm64-v8a/libsettingsplus_audio.so" "$HERE/native/audio_bridge.c"
  echo "native:  dialogue enhancer bridge built"
else
  echo "WARNING: clang/ld.lld not found: air-mouse helper not built (the air mouse will draw its own pointer)."
fi

# ---- package, align, sign ----------------------------------------------------------------------------
cp "$W/base.apk" "$W/unsigned.apk"
(cd "$W/dex" && zip -q -0 "$W/unsigned.apk" classes*.dex)
if [ -d "$W/native/lib" ]; then (cd "$W/native" && zip -q -0 -r "$W/unsigned.apk" lib); fi
"$ZIPALIGN" -f -p 4 "$W/unsigned.apk" "$W/aligned.apk"
if [ -z "$KEYSTORE" ]; then
  KEYSTORE="$HERE/keys/local-test.jks"
  if [ ! -f "$KEYSTORE" ]; then
    mkdir -p "$HERE/keys"; umask 077
    head -c 24 /dev/urandom | base64 | tr -d '/+=' > "$HERE/keys/local-test.pass"
    keytool -genkeypair -keystore "$KEYSTORE" -alias "$KS_ALIAS" -keyalg RSA -keysize 3072 -validity 10000 \
      -storepass:file "$HERE/keys/local-test.pass" -keypass:file "$HERE/keys/local-test.pass" -dname "CN=SettingsPlus local test" >/dev/null
  fi
  echo "WARNING: signed with the local TEST key app/keys/local-test.jks (not for publishing)."
  SIGN_PASS="file:$HERE/keys/local-test.pass"
else
  SIGN_PASS="${KS_PASS_ARG:-stdin}"
fi
APK="$OUT/SettingsPlus-$VERSION_NAME.apk"
"$APKSIGNER" sign --ks "$KEYSTORE" --ks-key-alias "$KS_ALIAS" --ks-pass "$SIGN_PASS" --out "$APK" "$W/aligned.apk"
"$APKSIGNER" verify "$APK"
echo "OK: $APK ($APP_ID, version $VERSION_NAME / $VERSION_CODE)"
