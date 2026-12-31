#!/bin/bash
# Records with the screen off and Android's deep sleep forced on, then checks for gaps.
set -e
P=io.github.dropkicktommy.caching.lab; MIN=${1:-20}
adb root; adb wait-for-device; sleep 5
adb install -r -g lab/build/outputs/apk/debug/lab-debug.apk
adb shell settings put secure location_mode 3
adb shell am start -W -n $P/caching.lab.LabActivity; sleep 3
adb shell am start-foreground-service -n $P/caching.lab.TrailService; sleep 5
adb shell dumpsys battery unplug; adb shell input keyevent 223; sleep 2
adb shell dumpsys deviceidle enable; adb shell dumpsys deviceidle force-idle
for i in $(seq 1 $((MIN * 6))); do adb emu geo fix -84.$((5000 + i)) 39.$((1000 + i)) >/dev/null; sleep 10; done
echo "SLEEP STATE $(adb shell dumpsys deviceidle get deep)"
adb shell run-as $P cat files/night.csv > night.csv
adb logcat -d -s AndroidRuntime:E | tail -30
python3 - "$MIN" <<'PY'
import sys
r=[l.strip().split(',') for l in open('night.csv') if l.count(',')==2]
def gap(k):
    t=[int(x[1]) for x in r if x[0]==k]; return len(t), max([b-a for a,b in zip(t,t[1:])] or [9e9])/60000
f,b=gap('FIX'),gap('BEAT'); print(f'NIGHT fixes={f[0]} longest gap={f[1]:.2f} min; beats={b[0]} longest gap={b[1]:.2f} min')
sys.exit(0 if f[1]<=5 and b[1]<=5 and b[0]>=int(sys.argv[1])-2 else 1)
PY
