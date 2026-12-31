#!/bin/bash
# Walks through the test app and saves a picture of each screen.
P=io.github.dropkicktommy.caching.lab; mkdir -p shots
adb install -r -g lab/build/outputs/apk/debug/lab-debug.apk; adb shell settings put secure location_mode 3
tap() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; B=$(adb shell cat /sdcard/u.xml | grep -oE "text=\"$1\"[^>]*bounds=\"[^\"]*\"" | grep -oE "bounds=.*" | grep -oE "[0-9]+" | head -4 | tr '\n' ' '); set -- $B; [ -n "$1" ] && adb shell input tap $((($1+$3)/2)) $((($2+$4)/2)) || echo "NOT FOUND"; sleep 3; }
shot() {
  adb exec-out screencap -p > shots/$1.png; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1
  echo "SCREEN $1 (size $(adb shell wm size | grep -oE '[0-9]+x[0-9]+'))"
  adb shell cat /sdcard/u.xml | tr '>' '\n' | grep -E 'text="[^"]+"' | sed -E 's/.* text="([^"]*)".*bounds="([^"]*)".*/  \2 \1/'
}
adb shell am start -W -n $P/caching.lab.LabActivity; sleep 3; shot 1-start
tap "Start"; sleep 14; shot 2-running; tap "Stop"
tap "Skip This Step"; shot 3-links
tap "Allow Links"; shot 4-settings; adb shell am start -n $P/caching.lab.LabActivity; sleep 2
adb shell pm set-app-links-user-selection --user 0 --package $P true dropkicktommy.github.io; adb shell pm set-app-links-allowed --user 0 --package $P true
adb shell am force-stop $P; adb shell am start -W -n $P/caching.lab.LabActivity; sleep 2; shot 5-links-allowed
tap "Skip This Step"; shot 6-night
tap "Start"; sleep 5; shot 7-recording; tap "Stop"; tap "Stop"; sleep 2; shot 8-night-done; tap "Next Step"; shot 9-report
adb logcat -d -s AndroidRuntime:E | tail -20
