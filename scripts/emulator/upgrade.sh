#!/usr/bin/env bash
# Update rehearsal (repro branch, not for merging): with a throwaway "release" key signed exactly
# as Shane's (test key handing over to it), on a real Android emulator:
#   1. 0.7.2 signed as the Release workflow signs it; places, settings and a home-screen widget set up
#   2. 0.7.3 signed by scripts/sign-candidate.sh (Linux Mint's apksigner) installed over it
#   3. the 0.7.2.1 rollback signed the same way installed over 0.7.3
# After each: same package, versionCode, settings and places kept byte for byte, widget still on the
# home screen, tapping it opens the app, no crash. Also: a test-key-only build and the original
# 0.7.2 (lower versionCode) are refused. Created By Shane BlackbuRn
set -u
D="$1"; OUT="${2:-upgrade-out}"
PKG=io.github.shanebl030glitch.rbsbweather
HERE="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$OUT"; n=0; FAIL=0
ok() { echo "UPGRADE OK: $1"; }
bad() { echo "UPGRADE FAIL: $1"; FAIL=1; }
shot() { n=$((n+1)); timeout 30 adb exec-out screencap -p > "$OUT/$(printf %02d $n)-$1.png"; }
dump() { timeout 30 adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; timeout 20 adb shell cat /sdcard/ui.xml > "$OUT/ui.xml" 2>/dev/null
  if grep -q "isn.t responding" "$OUT/ui.xml" 2>/dev/null; then bad "Android showed 'isn't responding'"; xy=$(python3 "$HERE/find.py" "$OUT/ui.xml" "Wait") && adb shell input tap $xy; sleep 2; fi; }
tap() { for i in 1 2 3 4 5 6; do dump; if xy=$(python3 "$HERE/find.py" "$OUT/ui.xml" "$1" "${2:-exact}"); then adb shell input tap $xy; return 0; fi; sleep 2; done; echo "(not found: '$1')"; return 1; }
crashes() { timeout 20 adb logcat -d -b crash 2>/dev/null | grep -A20 "Process: $PKG" | head -30; timeout 20 adb logcat -d 2>/dev/null | grep "ANR in $PKG" | head -3; }
clearlogs() { timeout 10 adb logcat -c; timeout 10 adb logcat -b crash -c 2>/dev/null; }
vcode() { adb shell dumpsys package $PKG | tr -d '\r' | grep -m1 -oE "versionCode=[0-9]+"; }
vname() { adb shell dumpsys package $PKG | tr -d '\r' | grep -m1 -oE "versionName=[^ ]+"; }
snap() {   # the app's settings + keys files, app stopped (root on the test image)
  adb shell am force-stop $PKG; sleep 2
  for f in rbsb-weather.xml rbsb-weather-keys.xml; do echo "--- $f"; adb shell "cat /data/data/$PKG/shared_prefs/$f 2>/dev/null" | tr -d '\r'; done > "$OUT/$1.prefs"
  adb shell "ls /data/data/$PKG/files /data/data/$PKG/shared_prefs 2>/dev/null" | tr -d '\r' > "$OUT/$1.files"
  sha256sum "$OUT/$1.prefs" | awk '{print $1}'; }
places() { python3 - "$OUT/$1.prefs" <<'PY'
import sys, re, html, json
t = open(sys.argv[1]).read()
m = re.search(r'<string name="settings">(.*?)</string>', t, re.S)
if not m: print("(no settings)"); sys.exit()
s = json.loads(html.unescape(m.group(1)))
pl = s.get("places") or s.get("locations") or []
print("places:", [p.get("name") for p in pl if isinstance(p, dict)], "| keys:", len(s), "| units:", {k: v for k, v in s.items() if "unit" in k.lower()})
PY
}
add_place() {   # $1 search text, $2 result to pick, $3 match (exact/starts)
  for t in 1 2 3 4; do
    adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3
    tap "Add a place" >/dev/null; sleep 2
    adb shell input text "$1"; sleep 10
    tap "$2" "${3:-exact}" && { sleep 8; return 0; }
    adb shell input keyevent KEYCODE_BACK; adb shell input keyevent KEYCODE_BACK; sleep 2
  done; return 1; }
on_home() { adb shell input keyevent KEYCODE_HOME; sleep 4; dump; grep -q "package=\"$PKG\"" "$OUT/ui.xml"; }
WBOX=""
place_widget() {   # through the launcher, as widget.sh does
  for attempt in 1 2 3; do
    adb shell input keyevent KEYCODE_HOME; sleep 2; adb shell input keyevent KEYCODE_HOME; sleep 2
    timeout 30 adb exec-out screencap -p > "$OUT/home-before.png"
    adb shell input swipe 540 1250 540 1250 1500; sleep 2
    tap "Widgets" || continue
    sleep 3; tap "Search" starts >/dev/null || tap "Search widgets" starts >/dev/null; sleep 1
    adb shell input text RBSB; sleep 3; adb shell input keyevent KEYCODE_ESCAPE 2>/dev/null; sleep 1
    dump
    if ! xy=$(python3 "$HERE/find.py" "$OUT/ui.xml" "RBSB-Weather with 5 days"); then
      tap "RBSB-Weather" >/dev/null; sleep 2; dump
      xy=$(python3 "$HERE/find.py" "$OUT/ui.xml" "RBSB-Weather with 5 days") || continue
    fi
    set -- $xy; px=$1; py=$(( $2 - 120 ))
    timeout 20 adb shell input draganddrop $px $py 540 700 2500 2>/dev/null || timeout 20 adb shell input swipe $px $py 540 700 4000
    sleep 4; dump; for b in "Add" "ADD" "Add automatically" "Create"; do python3 "$HERE/find.py" "$OUT/ui.xml" "$b" >/dev/null && tap "$b"; done
    if on_home; then sleep 3; timeout 30 adb exec-out screencap -p > "$OUT/home-after.png"
      WBOX=$(python3 "$HERE/diffbox.py" "$OUT/home-before.png" "$OUT/home-after.png") || WBOX=""
      echo "WIDGET PLACED at ${WBOX:-unknown}"; return 0; fi
  done; return 1; }
widget_ids() {   # widgets of the app bound to a host (the "Widgets:" part of Android's list)
  adb shell dumpsys appwidget 2>/dev/null | tr -d '\r' > "$OUT/appwidget.txt"
  awk '/^ *Widgets:/{w=1;next} /^ *(Hosts|Providers|Grants):/{w=0} w' "$OUT/appwidget.txt" | grep -c "$PKG" ; }
tap_widget() {   # $1 label: the app must come to the front and stay
  [ -n "$WBOX" ] || { bad "$1: widget position unknown"; return; }
  set -- $WBOX "$1"; local cx=$(( ($1 + $3) / 2 )) cy=$(( ($2 + $4) / 2 )) label="$5"
  adb shell input keyevent KEYCODE_HOME; sleep 3; clearlogs; adb shell input tap $cx $cy; sleep 8
  local top; top=$(adb shell dumpsys activity activities 2>/dev/null | grep -m1 -E "topResumedActivity|mResumedActivity")
  echo "$top" | grep -q "$PKG" && ok "$label: tapping the widget opened the app" || bad "$label: tapping the widget didn't open the app ($top)"
  C=$(crashes); [ -z "$C" ] || { bad "$label: crash"; echo "$C"; }
  shot "$label-after-widget-tap"; }
check_step() {   # $1 label, $2 expected versionCode
  local v; v=$(vcode); [ "$v" = "versionCode=$2" ] && ok "$1: installed as an update, $v $(vname)" || bad "$1: $v (expected $2)"
  adb shell input keyevent KEYCODE_HOME; sleep 30; shot "$1-home"
  if [ "$WIDGET" = yes ]; then
    on_home && ok "$1: widget still on the home screen" || bad "$1: widget gone from the home screen"
    local w; w=$(widget_ids); [ "${w:-0}" -ge 1 ] && ok "$1: widget still bound to the app ($w)" || { bad "$1: widget not bound"; head -40 "$OUT/appwidget.txt"; }
    tap_widget "$1"
  else echo "UPGRADE NOTE: $1: no widget on this emulator (it couldn't be placed), widget checks skipped"; fi
  adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 6
  dump; grep -q "Auckland" "$OUT/ui.xml" && ok "$1: Auckland shown in the app" || bad "$1: Auckland not shown"
  shot "$1-app"
  local h; h=$(snap "$1"); echo "PREFS $1: $h  $(places "$1")"
  if [ "$h" = "$BASE_HASH" ]; then ok "$1: settings and places identical, byte for byte"
  else
    diff "$OUT/base.prefs" "$OUT/$1.prefs" | head -20
    [ "$(places "$1")" = "$(places base)" ] && ok "$1: places and units identical (other settings: see the diff above)" || bad "$1: places or settings changed"
  fi
  diff -q "$OUT/base.files" "$OUT/$1.files" >/dev/null && ok "$1: same data files" || { echo "files:"; diff "$OUT/base.files" "$OUT/$1.files"; }
  C=$(crashes); [ -z "$C" ] || { bad "$1: crash"; echo "$C"; }
}

adb root >/dev/null 2>&1; sleep 4; adb wait-for-device
echo "Android $(adb shell getprop ro.build.version.release) (API $(adb shell getprop ro.build.version.sdk))"
for i in $(seq 1 40); do timeout 8 adb shell "ping -c 1 -W 3 geocoding-api.open-meteo.com" >/dev/null 2>&1 && break; sleep 3; done

echo "== 1. 0.7.2 as released (Release-workflow signing, rehearsal key)"
adb install "$D/r-0.7.2.apk" || { bad "0.7.2 didn't install"; exit 1; }
for p in POST_NOTIFICATIONS ACCESS_COARSE_LOCATION ACCESS_FINE_LOCATION ACCESS_BACKGROUND_LOCATION; do adb shell pm grant $PKG android.permission.$p 2>/dev/null; done
adb emu geo fix 174.8960 -36.9460 >/dev/null
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 8
add_place Auckland "Auckland, New Zealand" && ok "Auckland added" || bad "couldn't add Auckland"
add_place Wellington "Wellington" starts && ok "Wellington added" || echo "(couldn't add Wellington)"
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 2; tap "Menu" && tap "Settings"; sleep 3
tap "📍 Use my location" >/dev/null && echo "My location on"; sleep 10
for i in 1 2 3 4; do adb shell input swipe 540 1800 540 700 300; sleep 1; done
tap "Temperature in the status bar" >/dev/null && echo "temperature notification on"; sleep 3
adb shell input keyevent KEYCODE_BACK; sleep 2
WIDGET=no
if place_widget; then WIDGET=yes; ok "widget placed on the home screen"; w=$(widget_ids); echo "widgets bound before the update: $w"; [ "${w:-0}" -ge 1 ] || { bad "widget placed but not found in Android's widget list"; head -40 "$OUT/appwidget.txt"; }
else [ "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" -le 29 ] && echo "UPGRADE NOTE: the widget can't be placed by the launcher automation on Android 10 (as in the widget check, which runs on 12 and 14)" || bad "widget couldn't be placed"; fi
sleep 20; shot "0.7.2-home"
BASE_HASH=$(snap base); echo "PREFS base: $BASE_HASH  $(places base)"; cp "$OUT/base.prefs" "$OUT/0.7.2.prefs"
v=$(vcode); echo "0.7.2: $v $(vname)"

echo "== 2. 0.7.3 (signed by sign-candidate.sh) installed over it, as a normal update"
clearlogs
R=$(adb install -r "$D/r-0.7.3.apk" 2>&1); echo "$R"; echo "$R" | grep -q Success || bad "0.7.3 didn't install over 0.7.2"
check_step "0.7.3" 15

echo "== 3. Can't go back by installing the original 0.7.2 (lower versionCode)"
R=$(adb install -r "$D/r-0.7.2.apk" 2>&1); echo "$R"
echo "$R" | grep -q "DOWNGRADE" && ok "the original 0.7.2 is refused over 0.7.3 (version downgrade), so the rollback needs 0.7.2.1" || { echo "$R" | grep -q Success && bad "0.7.2 installed over 0.7.3 (unexpected)" || bad "unexpected answer"; }

echo "== 4. Rollback: 0.7.2.1 (signed by sign-candidate.sh) installed over 0.7.3"
clearlogs
R=$(adb install -r "$D/r-0.7.2.1.apk" 2>&1); echo "$R"; echo "$R" | grep -q Success || bad "0.7.2.1 didn't install over 0.7.3"
check_step "0.7.2.1" 16

echo "== 5. Forward again: a later build over the rollback is still possible (0.7.3 rebuilt as versionCode 17)"
if [ -f "$D/r-0.7.3-vc17.apk" ]; then
  R=$(adb install -r "$D/r-0.7.3-vc17.apk" 2>&1); echo "$R"; echo "$R" | grep -q Success && check_step "0.7.3-again" 17 || bad "couldn't update from the rollback"
fi

echo "== 6. A build signed only with the test key is refused (the release identity is kept)"
R=$(adb install -r "$D/t-0.7.3-vc18.apk" 2>&1); echo "$R"
echo "$R" | grep -q "UPDATE_INCOMPATIBLE\|signatures do not match\|INCONSISTENT_CERTIFICATES" && ok "test-key build refused" || bad "test-key build not refused as expected"

echo "== 7. Saved places still there at the end"
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 6; dump; grep -q "Auckland" "$OUT/ui.xml" && ok "Auckland still shown" || bad "Auckland missing"
[ $FAIL = 0 ] && echo "UPGRADE REHEARSAL: PASSED" || echo "UPGRADE REHEARSAL: PROBLEMS FOUND"
exit $FAIL
