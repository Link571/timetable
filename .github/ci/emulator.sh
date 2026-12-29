#!/usr/bin/env bash
set -euo pipefail
export ANDROID_SERIAL=emulator-5554
export PATH="$ANDROID_HOME/platform-tools:$PATH"
adb start-server
"$ANDROID_HOME/emulator/emulator" -avd timetable -port 5554 -no-window -no-snapshot \
  -no-audio -no-boot-anim -gpu swiftshader_indirect -accel on > emulator.log 2>&1 &
pid=$!
cleanup() {
  if [[ $1 != 0 ]]; then
    tail -100 emulator.log
    timeout 15 adb logcat -d > logcat.log || true
  fi
  kill "$pid" 2>/dev/null || true
}
trap 'cleanup $?' EXIT

for ((attempt=0; attempt<120; attempt++)); do
  kill -0 "$pid"
  if [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; then
    adb shell input keyevent 82
    for setting in window_animation_scale transition_animation_scale animator_duration_scale; do
      adb shell settings put global "$setting" 0
    done
    ./gradlew :app:connectedDebugAndroidTest
    exit 0
  fi
  sleep 3
done
echo "::error::Android emulator boot timeout"
exit 1
