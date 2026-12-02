# JDK 17 is REQUIRED. Source this file, then call `pin_jdk17` (or `jdk17_find` / `jdk17_install`).
# Why: apktool writes float constants as smali comments using Java's Float.toString, whose output changed in
# JDK 19 (JDK-4511638, shortest representation). Decoding with JDK 21 writes e.g. "# 3.3229018E9f" instead of
# "# 3.32290176E9f": the decoded tree no longer matches the recorded hashes (the dex itself is unchanged).
# r8/d8 8.0.40 also crashes (NullPointerException) on classes compiled by a JDK 21 javac.
# There is NO fallback to another version: if JDK 17 is missing, the scripts stop with a clear message.
jdk_major() { # major version of the java/javac binary $1 ("" if unknown)
  { "$1" -version 2>&1 || true; } | sed -n -e 's/.*version "\([0-9]*\)[."].*/\1/p' -e 's/^javac \([0-9]*\)[.].*/\1/p' | head -1 || true
}
jdk17_find() { # prints the home of an installed JDK 17 (java + javac both version 17)
  local d c=("${JDK17_HOME:-}")
  [ -x /usr/libexec/java_home ] && c+=("$(/usr/libexec/java_home -v 17 2>/dev/null || true)")   # macOS
  c+=(/usr/lib/jvm/java-17-openjdk* /usr/lib/jvm/temurin-17* /usr/lib/jvm/jdk-17* /usr/lib/jvm/jdk17)
  for d in "${c[@]}"; do
    [ -n "$d" ] && [ -x "$d/bin/java" ] && [ -x "$d/bin/javac" ] || continue
    [ "$(jdk_major "$d/bin/java")" = 17 ] && [ "$(jdk_major "$d/bin/javac")" = 17 ] && { echo "$d"; return 0; }
  done
  return 1
}
JDK17_MISSING_MSG="JDK 17 is required and was not found. Install it with ./setup.sh (Debian/Ubuntu: apt-get install openjdk-17-jdk-headless) or set JDK17_HOME. Other versions are refused: JDK 19+ changes apktool's decoded output (Float.toString) and breaks reproducibility; see README §'Why JDK 17'."
jdk17_install() { # Debian/Ubuntu only: install JDK 17 if missing, make it the system default (update-alternatives)
  local sudo="" j b
  [ "$(id -u)" -ne 0 ] && sudo="sudo"
  if ! jdk17_find >/dev/null; then
    command -v apt-get >/dev/null || { echo "ERROR: $JDK17_MISSING_MSG" >&2; return 1; }
    $sudo apt-get update -qq && $sudo apt-get install -y --no-install-recommends openjdk-17-jdk-headless
  fi
  j="$(jdk17_find)" || { echo "ERROR: $JDK17_MISSING_MSG" >&2; return 1; }
  if command -v update-alternatives >/dev/null; then
    for b in java javac jar; do
      update-alternatives --list "$b" 2>/dev/null | grep -qx "$j/bin/$b" && $sudo update-alternatives --set "$b" "$j/bin/$b" >/dev/null
    done
  fi
  return 0
}
pin_jdk17() { # put JDK 17 first (JAVA_HOME, PATH), UTF-8 locale and file encoding; stop if anything is not 17
  local j b v
  j="$(jdk17_find)" || { echo "ERROR: $JDK17_MISSING_MSG" >&2; return 1; }
  export JAVA_HOME="$j" PATH="$j/bin:$PATH" LC_ALL=C.UTF-8 LANG=C.UTF-8
  case " ${JAVA_TOOL_OPTIONS:-} " in *" -Dfile.encoding=UTF-8 "*) ;; *) export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:+$JAVA_TOOL_OPTIONS }-Dfile.encoding=UTF-8";; esac
  hash -r
  for b in java javac jar; do
    if [ "$b" = jar ]; then [ "$(command -v jar || true)" = "$j/bin/jar" ] || { echo "ERROR: 'jar' does not resolve to $j/bin/jar. $JDK17_MISSING_MSG" >&2; return 1; }; continue; fi
    v="$(jdk_major "$(command -v "$b" || echo /nonexistent)")"
    [ "$v" = 17 ] || { echo "ERROR: '$b' resolves to $(command -v "$b") (JDK ${v:-?}), JDK 17 required. $JDK17_MISSING_MSG" >&2; return 1; }
  done
  [ -n "${JDK17_QUIET:-}" ] || echo "env: JDK 17 ($JAVA_HOME), LC_ALL=C.UTF-8, file.encoding=UTF-8" >&2
  return 0
}
