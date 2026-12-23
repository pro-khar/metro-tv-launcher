#!/bin/bash
# Frame times and memory on the TV. Usage: tools/measure.sh [ip:port] [all|motion]
D="${1:?usage: measure.sh ip:port}"; P=dev.prakhar.metro
t() { "$HOME/Library/Android/sdk/platform-tools/adb" -s "$D" shell "$@"; }
frames() { t "dumpsys gfxinfo $P" | tr -d '\r' | awk -v n="$1" '/Total frames/{f=$NF}/Janky frames:/{j=$3" "$4}/50th perc/{a=$NF}/90th perc/{b=$NF}/95th perc/{c=$NF}/Number Slow UI/{u=$NF}/Slow issue draw/{d=$NF}/Slow bitmap/{m=$NF} END{printf "%-22s frames %-4s janky %-13s p50 %-6s p90 %-6s p95 %-6s slowUI %s slowDraw %s slowUpload %s\n",n,f,j,a,b,c,u,d,m}'; }
zero() { t "dumpsys gfxinfo $P reset >/dev/null"; }
t "am start -n $P/.Home >/dev/null 2>&1; sleep 2; input keyevent BACK; sleep 1"
if [ "${2:-all}" = all ]; then
zero; t 'for i in 1 2 3 4 5 6 7 8; do input keyevent DPAD_RIGHT; done; for i in 1 2 3 4 5 6 7 8; do input keyevent DPAD_LEFT; done; sleep 1'; frames "moving and scrolling"
zero; t 'sleep 12'; frames "idle, live tiles"
fi
for n in 1 2 3; do t 'input keyevent HOME; sleep 2'; zero; t "am start -n $P/.Home >/dev/null 2>&1; sleep 1.8"; frames "entrance $n"; done
for n in 1 2 3; do t 'am start -a android.settings.SETTINGS >/dev/null 2>&1; sleep 2'; zero; t 'input keyevent BACK; sleep 2'; frames "back to start $n"; done
t 'for i in 1 2 3 4 5 6; do input keyevent DPAD_RIGHT; done; sleep 1'
for n in 1 2; do zero; t 'input keyevent DPAD_CENTER; sleep 1.5'; frames "opening settings $n"; zero; t 'input keyevent BACK; sleep 2'; frames "coming back $n"; done
echo; t "dumpsys meminfo $P" | grep -E 'Native Heap:|Java Heap:|TOTAL:'; t 'grep MemAvailable /proc/meminfo'
