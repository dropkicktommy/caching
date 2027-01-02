# Uses the real app the way a person would, with the emulator's GPS chip instead of a fake location.
set -e
P=io.github.dropkicktommy.spotquest; API=$1; mkdir -p app-shots
gradle :app:installDebug -q
adb shell pm grant $P android.permission.ACCESS_COARSE_LOCATION; adb shell pm grant $P android.permission.ACCESS_FINE_LOCATION
adb shell settings put secure location_mode 3
for f in $(adb shell ls /data/local/tmp | tr -d "\r" | grep "^race-.*png$"); do adb pull /data/local/tmp/$f app-shots/$API-$f >/dev/null; done
adb shell locksettings set-disabled true || true; adb shell input keyevent 82
shot() { adb exec-out screencap -p > "app-shots/$API-$1.png"; }
find() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1 || true; adb shell cat /sdcard/u.xml | python3 -c "
import re,sys
m=re.search(r'(?:text|content-desc)=\"'+re.escape(sys.argv[1])+r'\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',sys.stdin.read())
print((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2) if m else sys.exit(1)" "$1"; }
tap() { for i in $(seq 1 24); do if xy=$(find "$1") && { [[ "$1" != "View "* || "$1" = "View Standings" ]] || [ "${xy#* }" -lt 1950 ]; }; then adb shell input tap $xy; sleep 1; return; fi; [ $i -gt 2 ] && adb shell input swipe 500 1500 500 750; sleep 2; done; echo "NOT FOUND: $1"; shot missing; return 1; }
go() { for i in $(seq 1 $3); do adb emu geo fix $1 $2 >/dev/null; sleep 1; done; }
adb emu geo fix -101.9871 35.1872
adb shell cmd uimode night yes; adb shell am start -n $P/caching.app.MainActivity >/dev/null; sleep 5; shot welcome; tap "Look Around"
adb shell input keyevent 3
for mode in no yes; do
  adb shell cmd uimode night $mode; adb shell am force-stop $P; sleep 1
  adb shell am start -n $P/caching.app.MainActivity >/dev/null; sleep 4; shot races-$mode
  tap "Discover"; shot discover-$mode; tap "Profile"; shot profile-$mode; tap "Quests"
  for look in Retro Modern Standard; do tap "Profile"; tap "$look"; tap "Quests"; tap "View"; tap "Humbly Accept"; shot look-$look-$mode; if [ $look != Standard ] && xy=$(find "Dial light"); then y=${xy#* }; adb shell input swipe 540 $y 1000 $y 300; sleep 1; shot full-$look-$mode; adb shell input swipe 540 $y 80 $y 300; sleep 1; shot dark-$look-$mode; adb shell input tap 500 $y; sleep 1; fi; tap "Back"; tap "Back"; done
  tap "View"; shot invite-$mode; tap "Humbly Accept"; shot live-$mode; sleep 2; shot leg1-$mode; tap "Fast Forward"; shot jump-$mode; sleep 6; shot leg2-$mode; tap "Fast Forward"; sleep 7; shot leg3-$mode; tap "Finish"; shot finished-$mode; tap "View Standings"; shot standings-$mode; tap "Back to Quests"
  tap "Create"; shot create-$mode; tap "Record a Spot"
  for i in $(seq 1 60); do adb emu geo fix -101.9871 35.1872 >/dev/null; if find "Location Locked" >/dev/null; then break; fi; sleep 1; done
  find "Location Locked" >/dev/null && echo "REAL GPS LOCKED api=$API tries=$i" || { shot nolock; echo "GPS NEVER LOCKED"; exit 1; }
  shot record-$mode; tap "Only you see this"; adb shell input text "Tower-$mode"; adb shell input keyevent 4; sleep 1
  if find "Keep Editing" >/dev/null; then shot unsaved-$mode; tap "Keep Editing"; fi
  tap "Remote"; tap "Walk"; tap "Any hour"; shot filled-$mode; tap "Next: Spot Details"; tap "Parking: Yes"; shot details-$mode; tap "Wheels and Access"; tap "Step-free: Yes"; shot access-$mode; tap "Save"; tap "Save Spot"; sleep 1
  find "Tower-$mode" >/dev/null && echo "SAVED $mode"; tap "Tower-$mode"; shot saved-$mode
done
# A built-in quest on real GPS: accept it, drive a little, arrive, read the story
tap "Back"; tap "Explore"; shot friend-create; tap "The Flat Rock"; adb shell input text "Quarry"; adb shell input keyevent 4; tap "I’m allowed to send people here"; tap "Next: Send It"; sleep 1
if find "Your Nickname" >/dev/null; then shot friend-name; adb shell input tap 540 $(find "Nickname" | cut -d' ' -f2); adb shell input text "Dana"; adb shell input keyevent 4; tap "Save and Continue"; fi
shot friend-sent; tap "QR Code"; sleep 2; shot friend-code; tap "Back"; tap "Remove from My List"; tap "Confirm Remove"
tap "Race Now"; shot now-start; tap "Start a Group"; go -84.5120 39.1250 8; shot now-lobby; tap "Show Code"; sleep 1; shot now-code; tap "Back"; tap "Cancel Race"
tap "Profile"; tap "Settings"; shot settings; tap "Accessibility"; shot settings-on; tap "Accessibility"; tap "Privacy"; shot privacy; tap "Back"; tap "Back"
tap "Retro"
tap "Discover"; tap "Explore"; shot explore-list; tap "View One Lane Over"; shot explore-invite; tap "Tap for words"; shot explore-words
tap "Go as a Team"; shot team-pick; adb shell input tap 540 $(find "Team name" | cut -d' ' -f2); adb shell input text "Trailmix"; adb shell input keyevent 4; tap "Create Team"; sleep 1; if find "Your Nickname" >/dev/null; then adb shell input tap 540 $(find "Nickname" | cut -d' ' -f2); adb shell input text "Dana"; adb shell input keyevent 4; tap "Save and Continue"; fi; shot team-new; tap "Back"; shot team-invite
python3 .github/hike.py > /tmp/h.json; adb push /tmp/h.json /data/local/tmp/h.json >/dev/null; adb shell chmod 644 /data/local/tmp/h.json; adb shell run-as $P mkdir -p files/hikes; adb shell run-as $P cp /data/local/tmp/h.json files/hikes/cin-bridge.json
tap "Humbly Accept"; go -84.2000 39.0200 6; shot explore-live; tap "Team"; shot team-live; tap "Back";
if find "Show the climb chart" >/dev/null; then tap "Show the climb chart"; sleep 1; shot explore-chart; tap "Show the dial light"; else shot explore-chart; fi
 tap "Safety"; sleep 3; shot explore-safety; tap "Back"; tap "Stop"; shot explore-stop; set -- $(find "It waits for you on Quests."); adb shell input tap $1 $(($2+120)); sleep 2; shot explore-paused; tap "Resume"; go -84.2000 39.0200 3
for i in $(seq 1 8); do adb emu geo fix -84.2000 $(python3 -c "print(39.02+$i*0.0004)") >/dev/null; sleep 1; done
if find "I’m Driving" >/dev/null; then shot explore-check; tap "I’m Driving"; fi
for i in $(seq 9 16); do adb emu geo fix -84.2000 $(python3 -c "print(39.02+$i*0.0004)") >/dev/null; sleep 1; done; shot explore-driving
go -84.18722 39.13111 12; shot explore-found; adb shell input swipe 500 1700 500 700; sleep 1; shot explore-trip; adb shell input swipe 500 1700 500 700; sleep 1; shot explore-trip2; adb shell input swipe 500 700 500 1700; sleep 1; adb shell input swipe 500 700 500 1700; sleep 1; py=$(find "Whole Trip" | cut -d' ' -f2); if [ -n "$py" ]; then for i in 1 2 3; do adb shell input swipe 900 $py 150 $py 300; sleep 1; done; adb shell input tap 820 $py; sleep 1; fi; shot explore-leg; adb shell input swipe 500 1700 500 800; sleep 1; shot explore-leg2; find "Spot Found" >/dev/null && echo "EXPLORE FOUND" || echo "EXPLORE NOT FOUND"
tap "Find Another"; shot explore-after; tap "Profile"; shot explore-profile
for x in "Navy Retro" "Forest Modern" "Oxblood Standard" "Graphite Retro"; do set -- $x; tap "Profile"; tap "$2"; tap "$1"; shot color-$1-profile; tap "Quests"; shot color-$1-home; tap "View"; tap "Humbly Accept"; sleep 2; shot color-$1-dials; tap "Back"; tap "Back"; done
adb logcat -d -s AndroidRuntime:E | tail -20
# The opening screen, caught frame by frame from a cold start
for s in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $s 1; done
adb shell am force-stop $P; sleep 2
adb shell screenrecord --time-limit 4 /sdcard/o.mp4 & sleep 1; adb shell am start -n $P/caching.app.MainActivity >/dev/null; wait; adb pull /sdcard/o.mp4 app-shots/$API-opening.mp4 >/dev/null
