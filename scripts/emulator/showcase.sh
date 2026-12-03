#!/usr/bin/env bash
# Visual review of RBSB-Weather for Android 0.7.3 (repro branch, not for merging; no app change):
# screenshots and screen recordings of the real app on an Android 14 emulator, at exact moments.
# The sky is drawn from the phone's clock, so the emulator's clock and time zone are set to each
# moment (cmd alarm set-time / set-timezone); the status bar then shows that place's local time.
# Weather comes from the live forecast at the time of capture. Created By Shane BlackbuRn
set -u
APK="$1"; OUT="${2:-showcase-out}"; MOMENTS="$3"
PKG=io.github.shanebl030glitch.rbsbweather
HERE="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$OUT/media"
log() { echo "SHOWCASE: $*"; }
dump() { timeout 30 adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; timeout 20 adb shell cat /sdcard/ui.xml > "$OUT/ui.xml" 2>/dev/null; }
tap() { for i in 1 2 3 4 5 6; do dump; if xy=$(python3 "$HERE/find.py" "$OUT/ui.xml" "$1" "${2:-exact}"); then adb shell input tap $xy; return 0; fi; sleep 2; done; log "not found: '$1'"; return 1; }
shot() { timeout 30 adb exec-out screencap -p > "$OUT/media/$1.png"; log "picture $1.png"; }
set_tz() { adb shell cmd alarm set-timezone "$1" >/dev/null 2>&1 || adb shell service call alarm 3 s16 "$1" >/dev/null; }
set_ms() { adb shell cmd alarm set-time "$1" >/dev/null 2>&1; }
real_now() { python3 -c 'import time; print(int(time.time()*1000))'; }
add_place() {   # $1 search text, $2 the exact search result to tap (not the search box)
  for t in 1 2 3 4; do
    adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 3
    tap "Add a place" >/dev/null; sleep 2
    adb shell input text "$1"; sleep 10
    dump; grep -o 'text="[^"]*"' "$OUT/ui.xml" | grep -i "${1//%s/ }" | head -5
    if xy=$(python3 "$HERE/find.py" "$OUT/ui.xml" "$2"); then adb shell input tap $xy; sleep 8; log "added $2"; return 0; fi
    adb shell input keyevent KEYCODE_BACK; adb shell input keyevent KEYCODE_BACK; sleep 2
  done; log "could not add $1"; return 1; }
page() {   # $1: 0-based page in the order the places were added
  adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 1
  tap "Forecast" >/dev/null 2>&1
  for i in 1 2 3 4 5; do adb shell input swipe 150 900 950 900 250; sleep 0.4; done
  for i in $(seq 1 "$1"); do adb shell input swipe 950 900 150 900 250; sleep 1.2; done
  sleep 2; }
on_page_name() { dump; grep -oE 'text="(Auckland|Sydney|London|New York)[^"]*"' "$OUT/ui.xml" | head -1; }
idx() { case "$1" in Auckland) echo 0;; Sydney) echo 1;; London) echo 2;; "New York") echo 3;; esac; }
REC_PID=""
record() { # $1 name, $2 seconds; records in the background (REC_PID)
  adb shell rm -f /sdcard/rec.mp4; adb shell screenrecord --time-limit "$2" --bit-rate 6000000 /sdcard/rec.mp4 & REC_PID=$!; }
pull_rec() { sleep 2; adb pull /sdcard/rec.mp4 "$OUT/media/$1.mp4" >/dev/null 2>&1 && log "video $1.mp4 ($(du -h "$OUT/media/$1.mp4" | cut -f1))" || log "video $1 FAILED"; }
timelapse() { # $1 name, $2 tz, $3 start ms, $4 end ms, $5 step minutes, $6 page
  set_tz "$2"; set_ms "$3"; page "$6"; sleep 6
  local steps=$(( ($4 - $3) / ($5 * 60000) )); local secs=$(( steps * 6 / 10 + 8 ))
  [ $secs -gt 170 ] && secs=170
  record "$1" "$secs"; sleep 2
  local t=$3
  while [ $t -le $4 ]; do set_ms "$t"; sleep 0.3; t=$(( t + $5 * 60000 )); done
  wait "$REC_PID" 2>/dev/null; pull_rec "$1"; }

adb root >/dev/null 2>&1; sleep 4; adb wait-for-device
adb shell settings put global auto_time 0; adb shell settings put global auto_time_zone 0
adb shell settings put system time_12_24 24     # a 24-hour clock in the status bar
adb shell settings put system screen_off_timeout 1800000; adb shell svc power stayon true
adb shell cmd statusbar collapse >/dev/null 2>&1
for i in $(seq 1 40); do timeout 8 adb shell "ping -c 1 -W 3 api.open-meteo.com" >/dev/null 2>&1 && break; sleep 3; done
adb install "$APK" >/dev/null && log "installed $(adb shell dumpsys package $PKG | grep -m1 -oE 'versionName=[^ ]+')"
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null
adb shell am start -W -n $PKG/.MainActivity >/dev/null; sleep 8
add_place Auckland "Auckland, New Zealand"
add_place Sydney "Sydney, New South Wales, Australia"
add_place London "London, England, United Kingdom"
add_place "New%sYork" "New York, United States"
for p in 0 1 2 3; do page $p; log "page $p: $(on_page_name)"; done
want="Auckland, New Zealand|Sydney, New South Wales, Australia|London, England, United Kingdom|New York, United States"
got=""; for p in 0 1 2 3; do page $p; got="$got|$(on_page_name | sed -E 's/text="([^"]*)"/\1/')"; done
[ "${got#|}" = "$want" ] && log "PLACES OK: $want" || { log "PLACES WRONG: ${got#|}"; exit 1; }

log "== the moments"
python3 - "$MOMENTS" > "$OUT/plan.txt" <<'PY'
import json, sys
for m in json.load(open(sys.argv[1])): print(m["key"], m["tz"], m["epoch_ms"], m["city"].replace(" ", "_"))
PY
exec 3< "$OUT/plan.txt"
while read -r -u 3 key tz ms city; do
  set_tz "$tz"; set_ms "$ms"; page "$(idx "${city//_/ }")"; sleep 7
  log "$key: on screen $(on_page_name), device $(adb shell date '+%a %d %b %Y %H:%M %Z' | tr -d '\r')"
  shot "$key"
done
exec 3<&-

log "== time-lapses (the clock stepped while recording)"
ms() { python3 -c "import datetime as d, zoneinfo as z, sys; print(int(d.datetime($1, tzinfo=z.ZoneInfo('$2')).timestamp()*1000))"; }
timelapse "video-1-auckland-day-timelapse" Pacific/Auckland "$(ms '2026,12,4,5,30' Pacific/Auckland)" "$(ms '2026,12,4,21,15' Pacific/Auckland)" 10 0
timelapse "video-2-london-day-timelapse" Europe/London "$(ms '2026,12,4,7,20' Europe/London)" "$(ms '2026,12,4,16,30' Europe/London)" 6 2
timelapse "video-3-auckland-full-moon-night-timelapse" Pacific/Auckland "$(ms '2026,12,24,20,30' Pacific/Auckland)" "$(ms '2026,12,25,6,30' Pacific/Auckland)" 6 0

log "== back to the real time: live weather, playback, widget"
set_tz Pacific/Auckland; adb shell settings put global auto_time 1; sleep 3; set_ms "$(real_now)"; sleep 3
log "device now: $(adb shell date '+%a %d %b %Y %H:%M %Z' | tr -d '\r')"
for p in 0 1 2 3; do
  page $p; sleep 6; n=$(on_page_name | sed -E 's/text="([^",]*).*/\1/; s/ /-/g')
  record "video-4-live-weather-$p-${n:-page$p}" 10; wait "$REC_PID" 2>/dev/null; pull_rec "video-4-live-weather-$p-${n:-page$p}"
  shot "live-weather-$p-${n:-page$p}"
done
page 0; sleep 4
record "video-5-auckland-playback" 30; sleep 2
tap "Play the coming hours in the sky (an hour a second)" || log "Play button not found"
wait "$REC_PID" 2>/dev/null; pull_rec "video-5-auckland-playback"
dump; grep -oE 'text="▶ Forecast for[^"]*"' "$OUT/ui.xml" | head -1
shot "playback-end"
tap "Now" >/dev/null 2>&1; sleep 3

log "== home-screen widget"
WIDGET=no
for attempt in 1 2 3; do
  adb shell input keyevent KEYCODE_HOME; sleep 2; adb shell input keyevent KEYCODE_HOME; sleep 2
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
  adb shell input keyevent KEYCODE_HOME; sleep 4; dump
  grep -q "package=\"$PKG\"" "$OUT/ui.xml" && { WIDGET=yes; break; }
done
log "widget placed: $WIDGET"
sleep 30; shot "widget-1-home-screen-live"
record "video-6-widget-live" 15; wait "$REC_PID" 2>/dev/null; pull_rec "video-6-widget-live"
for m in "auckland-1-sunrise" "moon-5-full-auckland"; do
  line=$(grep "^$m " "$OUT/plan.txt"); set -- $line
  adb shell settings put global auto_time 0; set_tz "$2"; set_ms "$3"; sleep 40
  shot "widget-2-at-$m"
done
adb shell settings put global auto_time 1
C="$(adb logcat -d -b crash 2>/dev/null | grep -A20 "Process: $PKG" | head -30)$(adb logcat -d 2>/dev/null | grep "ANR in $PKG" | head -3)"
[ -z "$C" ] && log "no crash, no ANR" || { log "CRASH/ANR:"; echo "$C"; }
ls -la "$OUT/media"
