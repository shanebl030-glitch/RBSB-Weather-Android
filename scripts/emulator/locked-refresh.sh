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
# 0.8.2 (INTERVAL_TEST=1): two more rounds set "Refresh the weather" and the Galaxy Watch interval to
# 15 minutes, lock the phone in forced deep Doze and leave it alone, with no test alarms: only the
# app's own. First with battery "Unrestricted" (the recommended setting) for 48 minutes, which must
# show refreshes at most 20 minutes apart; then with battery optimised (Android's default) for 33
# minutes, measured and reported only, because Android may hold alarms and network back then. Then it reads the refresh log and measures each real
# interval, and checks that every refresh handed the weather to the watch inside the same background
# job (before the job's own summary line), while the phone was idle. This emulator has no Wear OS,
# so the hand-off reports "Wear OS isn't available": that shows the step ran, not delivery (the
# paired test is on Shane's phone and watch).
# Prints LOCKED/ROUND/INTERVAL lines and a final RESULT. Created By Shane BlackbuRn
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
# 0.8.3: today's weather requests as the app counted them when sending (host and count per line, after the date)
rstats() { timeout 10 adb exec-out run-as $PKG cat files/weather-requests.txt 2>/dev/null | awk 'NR==1 {d=$1} NR>1 {s+=$2} END {print (d==""?"none":d) "/" s+0}'; }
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

# 0.8.2: the real interval at 15 minutes, locked and idle, with only the app's own alarms.
# $1 label, $2 "yes" = battery "Unrestricted" (Android's Doze allow-list, what the app's Allow button and
# Samsung's Unrestricted do), $3 minutes, $4 "strict" = fail on a gap over 20 min (else measure only).
interval_round() {
  local label="$1" wl="$2" MINS="$3" strict="$4"
  echo; echo "=== ROUND: 15-minute interval, $label, locked in deep Doze for $MINS minutes (natural alarms only)"
  adb shell am set-inactive $PKG false 2>/dev/null; adb shell am set-standby-bucket $PKG 10 2>/dev/null
  if [ "$wl" = yes ]; then adb shell dumpsys deviceidle whitelist +$PKG >/dev/null; else adb shell dumpsys deviceidle whitelist -$PKG >/dev/null; fi
  echo "battery: $(adb shell dumpsys deviceidle whitelist | grep -q "$PKG" && echo 'Unrestricted (on the Doze allow-list)' || echo 'optimised (default)'); standby bucket: $(adb shell am get-standby-bucket $PKG | tr -d '\r ')"
  adb shell am broadcast -n $RCV -a io.github.shanebl030glitch.rbsbweather.test.INTERVAL --ei phone 15 --ei watch 15 >/dev/null
  adb shell am broadcast -n $RCV -a io.github.shanebl030glitch.rbsbweather.test.AGE --ei minutes 180 >/dev/null
  local START_LINE; START_LINE=$(rlog | wc -l)
  local REQ0; REQ0=$(rstats)
  adb shell dumpsys battery unplug
  adb shell input keyevent KEYCODE_SLEEP; sleep 3
  adb shell dumpsys deviceidle force-idle | tr -d '\r'
  # the first refresh: the forecast is 3 hours old, so the next alarm (the job sets it) starts the cycle
  adb shell am broadcast -n $RCV -a io.github.shanebl030glitch.rbsbweather.test.ALARM_IN --ei seconds 30 >/dev/null
  local T0 NOT_IDLE=0 st; T0=$(date +%s)
  while [ $(( $(date +%s) - T0 )) -lt $(( MINS * 60 )) ]; do
    sleep 60
    st=$(idle_state); [ "$st" = IDLE ] || { NOT_IDLE=$((NOT_IDLE + 1)); echo "(idle state at $(( ($(date +%s) - T0) / 60 )) min: $st)"; }
  done
  echo "phone stayed in deep Doze (IDLE) for the whole round: $([ $NOT_IDLE = 0 ] && echo yes || echo "no ($NOT_IDLE checks not IDLE)")"
  rlog | tail -n +$((START_LINE + 1)) > "$OUT/interval-log-$label.txt"
  local REQ1; REQ1=$(rstats)
  # the app counts per day (the phone's date): a round that crosses midnight can't be compared this way
  local DELTA=x
  if [ "${REQ0%%/*}" = "${REQ1%%/*}" ] || [ "${REQ0%%/*}" = none ]; then DELTA=$(( ${REQ1##*/} - ${REQ0##*/} )); fi
  echo "weather requests counted by the app during the round: $DELTA ($REQ0 -> $REQ1)"
  echo "--- refresh log during the round ($label)"; cat "$OUT/interval-log-$label.txt"
  python3 - "$OUT/interval-log-$label.txt" "$strict" "$DELTA" <<'PY' || FAIL=1
import sys, re, datetime as dt
strict = sys.argv[2] == "strict"
counted = int(sys.argv[3]) if len(sys.argv) > 3 and sys.argv[3].lstrip("-").isdigit() else None
logged_requests = 0; per_ok = []
lines = [l.rstrip("\n") for l in open(sys.argv[1], encoding="utf-8", errors="replace") if l.strip()]
def t(l):
    m = re.match(r"(\d{1,2} \w{3}) (\d\d:\d\d:\d\d)  (.*)", l)
    return (dt.datetime.strptime(m.group(2), "%H:%M:%S"), m.group(3)) if m else (None, l)
ev = [t(l) for l in lines]
jobs, cur, failed, alarms, scheduled = [], None, [], [], []
for tm, what in ev:
    if what.startswith("scheduled: next refresh about"):
        m = re.search(r"about (\d\d:\d\d:\d\d)", what); scheduled.append((tm, m.group(1) if m else "?"))
    if what.startswith("alarm fired"):
        alarms.append(tm)
        if cur is None or "start" not in cur: cur = {"alarm": tm}   # inside a running refresh, it belongs to the next one
        else: cur["late_alarm"] = tm
    elif what.startswith("refresh started"):
        if cur is not None and "start" in cur: cur = {}
        cur = (cur or {}); cur["start"] = tm; cur["trigger"] = what.split("[")[-1].rstrip("]")
    elif what.startswith("weather provider: OK") and cur is not None:
        cur["ok"] = tm
        m = re.search(r"(\d+) requests? sent", what)
        if m: logged_requests += int(m.group(1)); per_ok.append(int(m.group(1)))
    elif what.startswith("weather provider: FAILED"):
        m = re.search(r"\((\d+) requests? sent\)", what)
        if m: logged_requests += int(m.group(1))
        failed.append((tm, what[25:140])); cur = None
    elif what.startswith("background refresh: not due") or what.startswith("background refresh: not retried"):
        if cur is not None and "start" not in cur: cur = None        # an alarm that found the weather fresh; a refresh in progress continues
    elif what.startswith("saved on the phone: weather from") and cur is not None: cur["saved"] = tm
    elif what.startswith("watch: ") and cur is not None: cur["watch"] = tm; cur["watch_text"] = what
    elif what.startswith("widget: ") and cur is not None: cur["widget"] = tm
    elif (what.startswith("background refresh: fetched") or what.startswith("15-minute check: fetched")) and cur is not None:
        cur["end"] = tm; cur["idle"] = "(phone idle)" in what or "15-minute check" in what; jobs.append(cur); cur = None
def s(a, b): return int((b - a).total_seconds()) % 86400 if a and b else None
print("INTERVAL: refresh  trigger          alarm     started   provider  saved     watch     widget    end       idle  gap since last save")
prev = None; gaps = []; ok = True; handoff_ok = True
for i, j in enumerate(jobs, 1):
    f = lambda k: j[k].strftime("%H:%M:%S") if j.get(k) else "--:--:--"
    gap = s(prev, j.get("saved")) if prev else None
    if gap is not None: gaps.append(gap)
    prev = j.get("saved") or prev
    print(f"INTERVAL: {i:7d}  {j.get('trigger','?')[:15]:15s}  {f('alarm')}  {f('start')}  {f('ok')}  {f('saved')}  {f('watch')}  {f('widget')}  {f('end')}  {'yes' if j['idle'] else 'no ':3s}   {('%d min %02d s' % divmod(gap, 60)) if gap is not None else '(first)'}")
    if not (all(j.get(k) for k in ("saved", "watch", "end")) and j["saved"] <= j["watch"] <= j["end"]):
        ok = False; handoff_ok = False; print(f"INTERVAL: refresh {i}: the watch hand-off was NOT inside the job")
for tm, why in failed: print(f"INTERVAL: failed attempt {tm.strftime('%H:%M:%S')}: {why}")
print("INTERVAL: alarms set for: " + ", ".join(a for _, a in scheduled))
print("INTERVAL: alarms fired at: " + ", ".join(a.strftime("%H:%M:%S") for a in alarms))
if jobs: print("INTERVAL: watch step said: " + jobs[-1].get("watch_text", "?"))
print(f"INTERVAL: {len(jobs)} refreshes, {len(failed)} failed attempts; gaps between saves: " + (", ".join("%d:%02d" % divmod(g, 60) for g in gaps) or "none"))
print(f"INTERVAL: weather requests: {counted if counted is not None else 'not comparable (the round crossed midnight)'} counted by the app (as sent), {logged_requests} reported in the log; per successful refresh: {per_ok}")
if counted is not None and counted >= 0 and counted != logged_requests:
    ok = False; print("INTERVAL: FAIL: the app sent a different number of weather requests from what the log reports")
if strict:
    if any(n != 1 for n in per_ok): ok = False; print("INTERVAL: FAIL: a refresh needed more than one weather request")
    if len(jobs) < 3: ok = False; print("INTERVAL: FAIL: fewer than 3 refreshes in the round")
    if any(g > 20 * 60 for g in gaps): ok = False; print("INTERVAL: FAIL: a gap longer than 20 minutes")
    print("INTERVAL: " + ("PASS: refreshes about every 15 min, each handed to the watch inside its background job, phone locked and idle" if ok else "FAIL"))
else:
    print("INTERVAL: MEASURED ONLY (battery optimised: Android may hold alarms and network back; the interval isn't a pass/fail check). "
          + ("Every refresh that ran handed the weather over inside its job." if handoff_ok else "A refresh's hand-off was NOT inside its job: FAIL")
          + ("" if ok or not handoff_ok else " The request count did not match: FAIL"))
sys.exit(0 if ok else 1)
PY
  adb shell input keyevent KEYCODE_WAKEUP; sleep 1; adb shell wm dismiss-keyguard; sleep 2
  adb shell dumpsys deviceidle unforce >/dev/null; adb shell dumpsys battery reset
  adb shell dumpsys deviceidle whitelist -$PKG >/dev/null
}
if [ "${INTERVAL_TEST:-0}" = 1 ]; then
  interval_round unrestricted yes "${INTERVAL_MINUTES:-48}" strict
  interval_round optimised no "${INTERVAL_OPT_MINUTES:-33}" measure
fi

widget_report
C=$(crashes); [ -n "$C" ] && { echo "--- crash or ANR ---"; echo "$C"; FAIL=1; } || echo "no crash or ANR"
timeout 20 adb logcat -d 2>/dev/null | grep -E "RBSBRefresh|Widget|RBSB-Weather" | tail -15 | cut -c1-200
echo "--- refresh log"; rlog
[ $FAIL = 0 ] && echo "RESULT: PASS" || { echo "RESULT: FAIL"; exit 1; }
