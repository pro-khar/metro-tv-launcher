#!/bin/bash
# Bring back Google's launcher as the home screen. Usage: ./restore-google-home.sh ip:port
# Run this BEFORE uninstalling metro, or the TV has no home screen.
ADB="${ANDROID_HOME:-$HOME/Library/Android/sdk}/platform-tools/adb"; D="${1:?give the TV address, ip:port}"; G=com.google.android.tvlauncher
"$ADB" connect "$D"
"$ADB" -s "$D" shell "pm enable --user 0 $G; cmd package set-home-activity $G/.MainActivity; sleep 1; input keyevent HOME; sleep 2
echo home is now:; cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1"
