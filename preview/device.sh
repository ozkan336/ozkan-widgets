#!/bin/bash
# Sanal telefonda gerçek Health Connect denemesi
O=../out-dev; mkdir -p $O; P=com.ozkan.widgets; R=$P/.sleep.SleepWidgetProvider; S=$P/.sleep.SleepActivity
shot(){ adb exec-out screencap -p > $O/dev-$1.png; }
prefs(){ echo "== $1"; adb shell cat /data/data/$P/shared_prefs/sleep_widget.xml; }
adb root; sleep 4; adb wait-for-device; adb shell settings put system time_12_24 24
adb install -r app/build/outputs/apk/debug/app-debug.apk; adb install -r writer/build/outputs/apk/debug/writer-debug.apk

ui(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml | tr '>' '\n' | grep -o 'text="[^"]\+"\|package="[^"]*"' | uniq | head -${1:-24}; }
tap(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; b=$(adb shell cat /sdcard/u.xml | tr '>' '\n' | grep -i "text=\"$1\"" | head -1 | grep -o 'bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' | grep -o '[0-9]\+' | tr '\n' ' '); set -- "$1" $b; [ -z "$2" ] && { echo "BULUNAMADI $1"; return; }; echo "dokun: $1"; adb shell input tap $((($2+$4)/2)) $((($3+$5)/2)); sleep 4; }

g(){ for x in READ_SLEEP READ_HEALTH_DATA_IN_BACKGROUND; do adb shell pm grant $P android.permission.health.$x; done; }
g; sleep 8; echo "== bos health connect"; adb shell am start -W -n $S; sleep 8; ui; shot bos
tap "Health Connect'i aç"; sleep 3; echo "== hc acildi"; ui 12; shot hc
adb shell pm grant com.ozkan.sleepwriter android.permission.health.WRITE_SLEEP
adb shell am start -W -n com.ozkan.sleepwriter/.Main; sleep 8; adb shell am start -W -n $S; sleep 6; echo "== yazinca"; ui 14; adb shell input swipe 500 1800 500 200; sleep 2; ui 60 | tail -8; shot dolu
echo "== hatalar"; adb logcat -d | grep "FATAL\|SleepHealth" -A6 | head -30
