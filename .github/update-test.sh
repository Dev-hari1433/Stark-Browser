#!/usr/bin/env bash
# Installs a release over an earlier one that was in use, as people do, and opens it from its icon.
# Usage: update-test.sh <ABI>, with the APKs in old/ and apk/.
set -uo pipefail

case "${LEFTOVERS:-}" in starts=*) exec bash .github/start-test.sh "$1" "${LEFTOVERS#starts=}" ;; esac

app=dev.rustbrowser
file=rust-browser-$1.apk
mkdir -p results
adb logcat -G 16M || true
adb shell settings put global hide_error_dialogs 0
sleep 30
failed=0

icon() { adb shell monkey -p "$app" -c android.intent.category.LAUNCHER 1 > /dev/null 2>&1; }

picture() { adb exec-out screencap -p > "results/$1.png" || true; }

# The address bar is only there once the core, the engine and the first screen are.
opens() {
  for second in $(seq 3 3 60); do
    sleep 2
    adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
    # A slow emulator complains about its own home screen, over whatever is open.
    if adb shell cat /sdcard/ui.xml 2> /dev/null | grep -q "Launcher isn"; then adb shell am force-stop com.google.android.apps.nexuslauncher; fi
    if adb shell cat /sdcard/ui.xml 2> /dev/null | grep -q 'resource-id="address-bar"'; then
      echo "OPENS $1 after about $second s"
      picture "$1"
      return
    fi
  done
  echo "::error::$1: the browser does not open"
  picture "$1"
  adb shell cat /sdcard/ui.xml | grep -oE '(text|package)="[^"]+"' | sort -u | head -n 30
  adb shell "dumpsys activity activities | grep -E 'ResumedActivity|mCurrentFocus'; ps -A | grep rustbrowser; dumpsys package $app | grep -E 'versionName|firstInstall|lastUpdate|stopped='"
  adb logcat -d | grep -E "ActivityTaskManager|ActivityManager|RustBrowser" | grep "$app" | tail -n 40 | cut -c1-240
  # Where every thread of a browser that stands still is.
  adb root > /dev/null 2>&1 && adb wait-for-device
  if [ -z "$(adb shell pidof "$app")" ]; then echo "Its process does not run"; failed=1; return; fi
  adb shell "kill -3 \$(pidof $app)"; sleep 5
  adb shell 'cat $(ls -t /data/anr/* | head -n 1)' < /dev/null | grep -A25 -E '^"(main|DefaultDispatcher|Gecko)' | head -n 250
  failed=1
}

faults() {
  echo "=== Faults of $1"
  adb logcat -d | grep -E "RustBrowser|AndroidRuntime|FATAL|DEBUG  |Fatal signal|ActivityManager: (ANR|Process $app|Killing)|JavaScript Error|avc: +denied.*$app" | tail -n 60 | cut -c1-240
  adb logcat -c
}

adb install --abi "$1" "old/$file"
adb shell pm grant "$app" android.permission.POST_NOTIFICATIONS 2> /dev/null || true
icon; opens "1-before-the-update"
for page in https://example.com https://www.wikipedia.org; do
  adb shell am start -a android.intent.action.VIEW -d "$page" -p "$app" > /dev/null; sleep 12
done
picture "2-in-use"
faults "the version before"

# As the installer does it: over the browser, which may still be running.
adb install -r --abi "$1" "apk/$file"
adb shell dumpsys package "$app" | grep -E 'versionName|primaryCpuAbi'
icon; opens "3-after-the-update"
faults "the first start"
for start in 4 5; do
  adb shell am force-stop "$app"; sleep 2
  icon; opens "$start-again"
done
adb shell input keyevent HOME; sleep 3; adb shell am kill "$app"; sleep 2
icon; opens "6-after-android-ended-it"
adb reboot; adb wait-for-device; adb shell 'until [ "$(getprop sys.boot_completed)" = 1 ]; do sleep 2; done'; sleep 40
adb shell input keyevent 82
icon; opens "7-after-a-restart-of-the-phone"
faults "the later starts"
adb uninstall "$app"; adb install --abi "$1" "apk/$file"
icon; opens "8-new"
faults "a new installation"

# Everything as machine code, as phones have it after a night on the charger.
adb shell am force-stop "$app"
adb shell cmd package compile -m speed -f "$app"
icon; opens "8b-compiled"
faults "a compiled browser"

# A crash of native code at the start, which nobody can catch. The next start has to explain it.
adb root > /dev/null 2>&1 && adb wait-for-device
# `EngineSwitches` keeps the engine from writing machine code of its own in the main process.
areas=$(adb shell "grep -c js-executable /proc/\$(pidof $app)/maps" < /dev/null)
echo "GENERATED CODE in the main process: $areas areas"
[ "$areas" = 0 ] || [ "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" -lt 28 ] || { echo "::error::The engine did not read its switches"; failed=1; }
for round in 1 2 3; do
  # From the second crash on, Android puts a question of its own over everything.
  [ "$round" = 1 ] || adb shell settings put global hide_error_dialogs 1
  adb shell am force-stop "$app"; sleep 2
  icon; sleep 3
  adb shell "kill -11 \$(pidof $app)"; sleep 8
  icon; sleep 10
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
  texts=$(adb shell cat /sdcard/ui.xml | grep -oE 'text="[^"]+"'); echo "$texts" | cut -c1-900
  grep -q "The browser could not start" <<< "$texts" || { echo "::error::A native crash at the start is not explained"; failed=1; }
  picture "8c-native-crash-$round"
  adb shell cat /sdcard/ui.xml | grep -oE 'text="Open the browser"[^>]*bounds="[^"]+"' | grep -oE '[0-9]+' | tail -n 4 | tr '\n' ' ' > /tmp/button
  read -r left top right bottom < /tmp/button
  adb shell input tap $(((left + right) / 2)) $(((top + bottom) / 2))
  opens "8d-after-the-native-crash-$round"
  faults "native crash $round"
done

# What each of these leaves behind has to survive the update, too.
number=9
for test in ${LEFTOVERS:-}; do
  adb uninstall "$app" > /dev/null; adb uninstall "$app.e2e" > /dev/null
  adb install --abi "$1" "old/$file" > /dev/null; adb install old/e2e.apk > /dev/null
  timeout 300 adb shell am instrument -w -e class "$app.e2e.$test" "$app.e2e/androidx.test.runner.AndroidJUnitRunner" | grep -E '^(OK|FAILURES|Tests run)'
  adb logcat -c
  adb install -r --abi "$1" "apk/$file"
  icon; opens "$number-after-${test/\#/-}"
  sleep 10
  adb shell pidof "$app" > /dev/null || { echo "::error::$test: the browser has ended"; failed=1; }
  faults "$test"
  number=$((number + 1))
done
exit "$failed"
