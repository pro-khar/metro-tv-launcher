#!/bin/bash
# Make metro the home screen and turn Google's launcher off. Undo with restore-google-home.sh. Usage: ./make-metro-home.sh ip:port
ADB="${ANDROID_HOME:-$HOME/Library/Android/sdk}/platform-tools/adb"; D="${1:?give the TV address, ip:port}"; G=com.google.android.tvlauncher; M=dev.prakhar.metro
"$ADB" connect "$D"
"$ADB" -s "$D" shell "cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME" | grep -q "$M/.AsHome" \
  || { echo "metro isn't installed with home mode on. Nothing changed."; exit 1; }
"$ADB" -s "$D" shell "cmd package set-home-activity $M/.AsHome; pm disable-user --user 0 $G; am force-stop $G; sleep 1; input keyevent HOME; sleep 2
echo home is now:; cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1"
