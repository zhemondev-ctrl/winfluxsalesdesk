#!/usr/bin/env bash
# Run on a fresh GitHub-hosted Ubuntu VM. Never use a connected employee device.
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted ]]
tools="$ANDROID_HOME/cmdline-tools/latest/bin"
adb="$ANDROID_HOME/platform-tools/adb"
image='system-images;android-35;google_apis;x86_64'
package=space.trendflux.winflux.agent.debug
if [[ ! -c /dev/kvm ]]; then
  echo "::error::Android smoke test requires a KVM-enabled runner"
  exit 1
fi
# Restrict hardware acceleration to this disposable runner's account.
if [[ ! -w /dev/kvm ]]; then
  sudo chgrp "$(id -gn)" /dev/kvm
  sudo chmod g+rw /dev/kvm
fi
"$tools/sdkmanager" --install 'platform-tools' 'emulator' "$image"
# New command-line tools and emulator builds may pick different XDG defaults.
export ANDROID_USER_HOME="$RUNNER_TEMP/winflux-android"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
export ANDROID_EMULATOR_HOME="$ANDROID_USER_HOME"
mkdir -p "$ANDROID_AVD_HOME"
avd="$ANDROID_AVD_HOME/winflux_ci.avd"
echo no | "$tools/avdmanager" create avd --force --name winflux_ci --package "$image" --device pixel_6 --path "$avd"
test -s "$avd/config.ini"
if [[ ! -s "$ANDROID_AVD_HOME/winflux_ci.ini" ]]; then
  printf 'avd.ini.encoding=UTF-8\npath=%s\ntarget=android-35\n' "$avd" > "$ANDROID_AVD_HOME/winflux_ci.ini"
fi
"$ANDROID_HOME/emulator/emulator" -list-avds | grep -Fx winflux_ci
export ANDROID_SERIAL=emulator-5554
"$ANDROID_HOME/emulator/emulator" -avd winflux_ci -port 5554 -no-snapshot -no-window \
  -no-audio -no-boot-anim -gpu swiftshader_indirect -camera-back none -camera-front none \
  >"$RUNNER_TEMP/emulator.log" 2>&1 &
pid=$!
trap 'kill "$pid" 2>/dev/null || true' EXIT
for attempt in {1..120}; do
  if ! kill -0 "$pid"; then tail -40 "$RUNNER_TEMP/emulator.log"; exit 1; fi
  if [[ "$("$adb" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)" == 1 ]]; then break; fi
  sleep 2
done
[[ "$("$adb" shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]
"$adb" shell input keyevent 82
"$adb" install -r android-direct/app/build/outputs/apk/debug/app-debug.apk
"$adb" shell am start -W -n "$package/space.trendflux.winflux.agent.MainActivity"
python3 android-direct/scripts/check-login.py
echo 'API 35 emulator passed install, launch, language switch, empty sign-in guard and relaunch.' >> "$GITHUB_STEP_SUMMARY"
