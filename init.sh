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
# Extra Gradle args for the desktop run, e.g. CELIUM_DEBUG_NETWORK=1 ./init.sh
GRADLE_ARGS=()
[[ "${CELIUM_DEBUG_NETWORK:-}" == "1" ]] && GRADLE_ARGS+=("-Pcelium.debugNetwork=true")
[[ -n "${CELIUM_DATA_DIR:-}" ]] && GRADLE_ARGS+=("-Pcelium.dataDir=$CELIUM_DATA_DIR")

fail() { echo "error: $*" >&2; exit 1; }

check_java() {
  local java_bin="java"
  if [[ -n "${JAVA_HOME:-}" ]]; then
    java_bin="$JAVA_HOME/bin/java"
    [[ -x "$java_bin" ]] || fail "JAVA_HOME is set to '$JAVA_HOME' but there is no Java there. Point JAVA_HOME at a JDK $MIN_JAVA+ folder, or unset it."
  else
    command -v java >/dev/null 2>&1 || fail "Java not found. Install JDK $MIN_JAVA+ and set JAVA_HOME."
  fi
  local v
  v=$("$java_bin" -version 2>&1 | awk -F'"' '/version/ {print $2}' | cut -d. -f1)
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

sdk_dir() {
  if [[ -f local.properties ]] && grep -q '^sdk.dir=' local.properties; then
    sed -n 's/^sdk.dir=//p' local.properties | head -1
  else
    echo "${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
  fi
}

ADB=""
check_android() {
  if command -v adb >/dev/null 2>&1; then ADB="adb"
  elif [[ -x "$(sdk_dir)/platform-tools/adb" ]]; then ADB="$(sdk_dir)/platform-tools/adb"
  else fail "adb not found. Install Android SDK platform-tools (sdkmanager \"platform-tools\")."; fi
  local devices
  devices=$("$ADB" devices | awk 'NR>1 && $2=="device"' | wc -l)
  (( devices > 0 )) || fail "No Android device connected. Plug in a phone with USB debugging on, or start an emulator."
  echo "ok: $devices Android device(s)"
}

case "$MODE" in
  check)
    check_java; check_scaffold; check_sdk ;;
  desktop)
    check_java; check_scaffold
    ./gradlew :apps:desktop:run "${GRADLE_ARGS[@]}" ;;
  android)
    check_java; check_scaffold; check_sdk; check_android
    ./gradlew :apps:android:installDebug
    "$ADB" shell monkey -p "$ANDROID_PKG" -c android.intent.category.LAUNCHER 1 >/dev/null ;;
  test)
    check_java; check_scaffold; check_sdk
    ./gradlew test ;;
  *)
    fail "Unknown mode '$MODE'. Use: desktop | android | test | check" ;;
esac
