#!/usr/bin/env bash
# Start Celium Music.
#   ./init.sh            run the desktop app
#   ./init.sh android    build, install and launch the debug app on a connected device
#   ./init.sh test       run all unit tests
#   ./init.sh check      check prerequisites only
set -euo pipefail

cd "$(dirname "$0")"
MODE="${1:-desktop}"
ANDROID_PKG="app.celium.music.debug"
MIN_JAVA=21

fail() { echo "error: $*" >&2; exit 1; }

check_java() {
  command -v java >/dev/null 2>&1 || fail "Java not found. Install JDK $MIN_JAVA+ and set JAVA_HOME."
  local v
  v=$(java -version 2>&1 | awk -F'"' '/version/ {print $2}' | cut -d. -f1)
  [[ "$v" =~ ^[0-9]+$ ]] || fail "Could not read the Java version. Check JAVA_HOME."
  (( v >= MIN_JAVA )) || fail "Java $v found, but JDK $MIN_JAVA+ is required."
  echo "ok: Java $v"
}

check_scaffold() {
  [[ -x ./gradlew ]] || fail "Gradle project not set up yet (feature F001 in features.json). Nothing to run."
  echo "ok: Gradle wrapper"
}

check_sdk() {
  if [[ -f local.properties ]] && grep -q '^sdk.dir=' local.properties; then
    echo "ok: Android SDK (local.properties)"; return
  fi
  local sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
  [[ -n "$sdk" && -d "$sdk" ]] || fail "Android SDK not found. Set ANDROID_HOME, or create local.properties with sdk.dir=/path/to/sdk."
  echo "ok: Android SDK ($sdk)"
}

check_android() {
  command -v adb >/dev/null 2>&1 || fail "adb not found. Install Android SDK platform-tools and add them to PATH."
  local devices
  devices=$(adb devices | awk 'NR>1 && $2=="device"' | wc -l)
  (( devices > 0 )) || fail "No Android device connected. Plug in a phone with USB debugging on, or start an emulator."
  echo "ok: $devices Android device(s)"
}

case "$MODE" in
  check)
    check_java; check_scaffold; check_sdk ;;
  desktop)
    check_java; check_scaffold
    ./gradlew :apps:desktop:run ;;
  android)
    check_java; check_scaffold; check_sdk; check_android
    ./gradlew :apps:android:installDebug
    adb shell monkey -p "$ANDROID_PKG" -c android.intent.category.LAUNCHER 1 >/dev/null ;;
  test)
    check_java; check_scaffold; check_sdk
    ./gradlew test ;;
  *)
    fail "Unknown mode '$MODE'. Use: desktop | android | test | check" ;;
esac
