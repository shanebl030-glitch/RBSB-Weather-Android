#!/usr/bin/env bash
# 0.8.1: the weather is refreshed while the phone is locked (Shane, 5 Dec 2026: the widget took a
# long time to update after unlocking; the watch should get new weather while the phone is locked).
#
# On an emulator with the debug build ("RBSB-Weather dev"): add Auckland, put the widget on the
# home screen, lock the phone and force Android's deepest idle mode (Doze), make the saved forecast
# 3 hours old and set the refresh alarm a minute ahead (debug-only hook, shell only). Then check,
# while the phone stays locked and idle, that the weather is fetched and the widget redrawn; then
# unlock and read the widget at once. Round 2 does the same with the app in Android's "rare" standby
# bucket (an app not opened for days), where Android limits background work most.
# The app keeps its default battery setting (optimised): nothing is exempted.
# Prints LOCKED/ROUND lines and a final RESULT. Created By Shane BlackbuRn
set -u
APK="$1"; OUT="${2:-refresh-out}"
PKG=io.github.shanebl030glitch.rbsbweather.dev
ACT=$PKG/io.github.shanebl030glitch.rbsbweather.MainActivity
RCV=$PKG/io.github.shanebl030glitch.rbsbweather.background.RefreshTestReceiver
HERE="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$OUT"; FAIL=0; n=0
shot() { n=$((n+1)); timeout 30 adb exec-out screencap -p > "$OUT/$(printf %02d $n)-$1.png"; }
dump() { timeout 30 adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; timeout 20 adb shell cat /sdcard/ui.xml > "$OUT/ui.xml" 2>/dev/null; }
tap() { for _ in 1 2 3 4 5 6; do dump; if xy=$(python3 "$HERE/find.py" "$OUT/ui.xml" "$1" "${2:-exact}"); then adb shell input tap $xy; echo "tapped '$1'"; return 0; fi; sleep 2; done; echo "(not found: '$1')"; return 1; }
rlog() { timeout 10 adb exec-out run-as $PKG cat files/refresh-log.txt 2>/dev/null; }
fetched_at() { timeout 10 adb exec-out run-as $PKG sh -c 'cat files/forecasts/forecast-*.json' 2>/dev/null | grep -o '"fetchedAt":[0-9]*' | head -1 | cut -d: -f2; }
idle_state() { timeout 10 adb shell dumpsys deviceidle get deep | tr -d '\r'; }
crashes() { timeout 20 adb logcat -d -b crash 2>/dev/null | grep -A12 "Process: $PKG" | head -20; timeout 20 adb logcat -d 2>/dev/null | grep -E "ANR in $PKG" | head -3; }

adb install -r -g "$APK" | tail -1
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
adb shell dumpsys deviceidle whitelist | grep -q "$PKG" && echo "NOTE: the app is on the battery whitelist" || echo "battery optimisation: on (default, not exempted)"

# 1. a place, its forecast and the widget
for t in 1 2 3 4; do
  adb shell am start -n $ACT >/dev/null; sleep 4
  tap "Add a place" >/dev/null || tap "Add a place" >/dev/null; sleep 2
  adb shell input text Auckland; sleep 10
  tap "Auckland, New Zealand" && break
  adb shell input keyevent KEYCODE_BACK; adb shell input keyevent KEYCODE_BACK; sleep 2
done
sleep 12
F0=$(fetched_at); echo "forecast saved: fetchedAt=${F0:-none}"
[ -n "$F0" ] || { echo "LOCKED: no forecast was saved (no network?)"; FAIL=1; }

WIDGET=no
for attempt in 1 2 3; do
  adb shell input keyevent KEYCODE_HOME; sleep 2; adb shell input keyevent KEYCODE_HOME; sleep 2
  adb shell input swipe 540 1250 540 1250 1500; sleep 2
  tap "Widgets" || continue
  sleep 3; tap "Search" starts >/dev/null || tap "Search widgets" starts >/dev/null; sleep 1
  adb shell input text RBSB; sleep 3; adb shell input keyevent KEYCODE_ESCAPE 2>/dev/null; sleep 1
  dump
  xy=$(python3 "$HERE/find.py" "$OUT/ui.xml" "RBSB-Weather dev with 5 days") || { tap "RBSB-Weather" starts >/dev/null; sleep 2; dump; xy=$(python3 "$HERE/find.py" "$OUT/ui.xml" "RBSB-Weather dev with 5 days") || continue; }
  set -- $xy; timeout 20 adb shell input draganddrop $1 $(( $2 - 120 )) 540 700 2500 2>/dev/null || timeout 20 adb shell input swipe $1 $(( $2 - 120 )) 540 700 4000
  sleep 4; dump; for b in "Add" "ADD" "Add automatically" "Create"; do python3 "$HERE/find.py" "$OUT/ui.xml" "$b" >/dev/null && tap "$b" >/dev/null; done
  adb shell input keyevent KEYCODE_HOME; sleep 4; dump
  grep -q "package=\"$PKG\"" "$OUT/ui.xml" && { WIDGET=yes; break; }
done
echo "widget on the home screen: $WIDGET"; shot home-before
widget_updated() { dump; python3 - "$OUT/ui.xml" "$PKG" <<'PY'
import sys, re
x = open(sys.argv[1], encoding="utf-8", errors="replace").read()
# every visible text in the widget (its nodes carry the app's package): place, ↻ time, temperature...
texts = [m.group(1) for m in re.finditer(r'<node [^>]*text="([^"]+)"[^>]*package="' + re.escape(sys.argv[2]) + '"', x)]
print(" | ".join(texts) if texts else "(no widget text found)")
PY
}
sleep 15; echo "widget shows before (15 s after placing): $(widget_updated)"
widget_report() {   # what Android's widget service and the app's log say about the widget
  echo "--- appwidget service: our provider and widget ids"
  timeout 20 adb shell dumpsys appwidget 2>/dev/null | tr -d '\r' | grep -B2 -A8 "$PKG" | grep -E "provider|id=|Widget|views|hostId|appWidgetId" | head -20
  echo "--- the app's widget log"
  timeout 20 adb logcat -d 2>/dev/null | grep -E "RBSB-Weather|RBSBRefresh|TextNotDrawn|MainThreadText" | grep -v "Provider info" | head -40 | cut -c1-220
}
widget_report
if [ "${WIDGET_ONLY:-0}" = 1 ]; then echo "RESULT: WIDGET-ONLY RUN"; exit 0; fi
echo "--- alarm after setup"; timeout 20 adb shell dumpsys alarm | grep -B1 -A3 "$PKG" | grep -E "ELAPSED|RTC|tag=|origWhen|ALLOW_WHILE_IDLE|flags" | head -6
rlog | tail -3

round() {   # $1 = label
  local label="$1" before after waited log
  echo; echo "=== ROUND: $label"
  adb shell dumpsys battery unplug
  adb shell input keyevent KEYCODE_SLEEP; sleep 3
  adb shell dumpsys deviceidle force-idle | tr -d '\r'
  echo "screen off, idle state: $(idle_state)"
  adb shell am broadcast -n $RCV -a io.github.shanebl030glitch.rbsbweather.test.AGE --ei minutes 180 >/dev/null
  sleep 2; before=$(fetched_at); echo "forecast made 3 hours old: fetchedAt=$before"
  adb shell am broadcast -n $RCV -a io.github.shanebl030glitch.rbsbweather.test.ALARM_IN --ei seconds 60 >/dev/null
  sleep 1; rlog | tail -1
  waited=0; after=$before
  while [ $waited -lt 300 ]; do
    sleep 10; waited=$((waited + 10))
    after=$(fetched_at)
    [ -n "$after" ] && [ -n "$before" ] && [ "$after" -gt "$before" ] && break
  done
  local st; st=$(idle_state)
  log=$(rlog | tail -4)
  echo "$log"
  echo "after ${waited}s: fetchedAt=$after, idle state now: $st"
  if [ -n "$after" ] && [ -n "$before" ] && [ "$after" -gt "$before" ] && echo "$log" | grep -q "background refresh: fetched"; then
    echo "LOCKED ($label): weather fetched while locked ($( echo "$log" | grep -q 'phone idle' && echo 'phone in Doze' || echo 'Doze not reported'))"
  else
    echo "LOCKED ($label): NOT fetched within ${waited}s"; FAIL=1
  fi
  # unlock and read the widget straight away
  adb shell input keyevent KEYCODE_WAKEUP; sleep 1; adb shell wm dismiss-keyguard; sleep 2
  adb shell input keyevent KEYCODE_HOME; sleep 2
  echo "widget shows straight after unlocking: $(widget_updated) (device time $(adb shell date +%H:%M | tr -d '\r'))"
  shot "unlocked-$label"
  adb shell dumpsys deviceidle unforce >/dev/null; adb shell dumpsys battery reset
}

timeout 20 adb logcat -c
round active
# "rare": an app not opened for days. Android may move a just-used app straight back, so set it,
# make the app inactive, and report the bucket actually in force (the round is labelled with it).
adb shell am set-inactive $PKG true 2>/dev/null
adb shell am set-standby-bucket $PKG 40 2>&1 | tr -d '\r'
B=$(adb shell am get-standby-bucket $PKG | tr -d '\r ')
echo "standby bucket now: $B (10 active, 20 working set, 30 frequent, 40 rare, 45 restricted)"
[ "$B" = 40 ] || echo "NOTE: Android didn't keep the app in 'rare'; this round is in bucket $B"
round "bucket-$B"

widget_report
C=$(crashes); [ -n "$C" ] && { echo "--- crash or ANR ---"; echo "$C"; FAIL=1; } || echo "no crash or ANR"
timeout 20 adb logcat -d 2>/dev/null | grep -E "RBSBRefresh|Widget|RBSB-Weather" | tail -15 | cut -c1-200
echo "--- refresh log"; rlog
[ $FAIL = 0 ] && echo "RESULT: PASS" || { echo "RESULT: FAIL"; exit 1; }
