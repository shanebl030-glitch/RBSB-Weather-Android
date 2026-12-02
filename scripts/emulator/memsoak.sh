#!/usr/bin/env bash
# Memory soak (repro branch, not for merging): after stress.sh has set the app up, change tabs
# ROUNDS times (Moon, Earth, Wind, Warnings, Forecast) and sample memory every 6 rounds, to tell
# a real leak (steady growth) from the garbage-collection swings a single sample sees.
# Created By Shane BlackbuRn
set -u
OUT="${1:-mem-out}"; ROUNDS="${2:-48}"
PKG=io.github.shanebl030glitch.rbsbweather
HERE="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$OUT"
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > "$OUT/ui.xml" 2>/dev/null; }
tap() { for i in 1 2 3 4; do dump; if xy=$(python3 "$HERE/find.py" "$OUT/ui.xml" "$1" exact); then adb shell input tap $xy; return 0; fi; sleep 2; done; echo "(not found: '$1')"; return 1; }
sample() {   # label: total PSS, Java heap, native heap, graphics (kB)
  m=$(adb shell dumpsys meminfo $PKG 2>/dev/null | tr -d '\r')
  t=$(echo "$m" | grep -m1 "TOTAL PSS:" | awk '{print $3}')
  j=$(echo "$m" | grep -m1 "Java Heap:" | awk '{print $3}')
  n=$(echo "$m" | grep -m1 "Native Heap:" | awk '{print $3}')
  g=$(echo "$m" | grep -m1 "Graphics:" | awk '{print $2}')
  echo "MEM $1 pss=$t java=$j native=$n graphics=$g"; echo "$1 $t $j $n $g" >> "$OUT/mem.txt"; }
adb shell cmd statusbar collapse >/dev/null 2>&1
adb shell am start -W -n $PKG/.MainActivity >/dev/null 2>&1; sleep 10; tap "Forecast" >/dev/null; sleep 8
adb logcat -c; adb logcat -b crash -c 2>/dev/null
sample 0
for r in $(seq 1 "$ROUNDS"); do
  for t in Moon Earth Wind Warnings Forecast; do tap "$t" >/dev/null; sleep 3; done
  [ $((r % 6)) = 0 ] && { sleep 8; sample $r; }
done
adb shell am send-trim-memory $PKG RUNNING_LOW >/dev/null 2>&1; sleep 15; sample trim
C="$(adb logcat -d -b crash 2>/dev/null | grep -A25 "Process: $PKG" | head -30)$(adb logcat -d 2>/dev/null | grep "ANR in $PKG" | head -3)"
[ -n "$C" ] && { echo "MEM CRASH/ANR:"; echo "$C"; }
python3 - "$OUT/mem.txt" <<'PY'
import sys
rows=[l.split() for l in open(sys.argv[1])]
num=[(int(r[0]),[int(x) for x in r[1:]]) for r in rows if r[0].isdigit() and len(r)==5]
late=[(x,v) for x,v in num if x>=18]
def slope(i):
    xs=[x for x,_ in late]; ys=[v[i] for _,v in late]
    mx=sum(xs)/len(xs); my=sum(ys)/len(ys)
    return sum((a-mx)*(b-my) for a,b in zip(xs,ys))/sum((a-mx)**2 for a in xs)
names=["pss","java","native","graphics"]
print("MEM TREND (rounds 18 on, kB per 6 rounds): "+", ".join(f"{n} {slope(i)*6:+.0f}" for i,n in enumerate(names)))
print("MEM RANGE pss rounds 18 on: min %d max %d" % (min(v[0] for _,v in late), max(v[0] for _,v in late)))
PY
