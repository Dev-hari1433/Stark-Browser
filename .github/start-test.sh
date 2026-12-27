#!/usr/bin/env bash
# Starts a browser again and again, with the engine's code generator in the main process and
# without it, and counts how often it ends by itself.
# Usage: start-test.sh <ABI> <starts>, with the APK in apk/.
set -uo pipefail

app=dev.rustbrowser
config=/data/local/tmp/$app-geckoview-config.yaml
mkdir -p results
adb root > /dev/null 2>&1 && adb wait-for-device
adb logcat -G 16M || true
adb install --abi "$1" "apk/rust-browser-$1.apk"

starts() {
  crashes=0
  adb logcat -c
  for start in $(seq "$2"); do
    adb shell am force-stop "$app"
    adb shell pm clear "$app" > /dev/null
    adb shell am start -n "$app/.MainActivity" > /dev/null 2>&1
    sleep 9
    pid=$(adb shell pidof "$app")
    [ -n "$pid" ] || { crashes=$((crashes + 1)); echo "$1: start $start has ended"; }
    if [ "$start" = 1 ]; then
      echo "$1: $(adb shell "grep -c js-executable /proc/$pid/maps") areas of generated code"
      adb exec-out screencap -p > "results/$1.png"
    fi
  done
  echo "RESULT $1: $crashes of $2 starts ended by themselves"
  adb logcat -d | grep -E 'Fatal signal|debug config|Cmdline: dev.rust|js-executable.*|The start has failed' | cut -c1-220 | tail -n 40
}

adb shell rm -f "$config"
starts with-generator "$2"
adb shell am set-debug-app --persistent "$app"
printf 'prefs:\n  javascript.options.main_process_disable_jit: true\n' > /tmp/config.yaml
adb push /tmp/config.yaml "$config"; adb shell chmod 644 "$config"
starts without-generator "$2"
