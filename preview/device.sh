#!/bin/bash
O=../out-dev; mkdir -p $O; P=com.ozkan.widgets; S=$P/.battery.BatteryActivity
shot(){ adb exec-out screencap -p > $O/dev-$1.png; }
adb root; sleep 4; adb wait-for-device; adb shell settings put system time_12_24 24; off=$((15-10#$(date -u +%H))); [ $off -ge 0 ] && Z=Etc/GMT-$off || Z=Etc/GMT+$((-off)); adb shell cmd alarm set-timezone $Z; adb shell setprop persist.sys.timezone $Z; adb shell date
adb install -r app/build/outputs/apk/debug/app-debug.apk
for w in fitbit healthsync; do adb install -r writer/build/outputs/apk/$w/debug/writer-$w-debug.apk
for x in SLEEP HEART_RATE RESTING_HEART_RATE HEART_RATE_VARIABILITY STEPS; do adb shell pm grant test.$w.writer android.permission.health.WRITE_$x; done
adb shell am start -W -n test.$w.writer/com.ozkan.sleepwriter.Main; sleep 10; done; adb logcat -d | grep SLEEPTEST
for x in SLEEP HEART_RATE RESTING_HEART_RATE HEART_RATE_VARIABILITY STEPS HEALTH_DATA_IN_BACKGROUND; do adb shell pm grant $P android.permission.health.READ_$x; done
adb shell am start -W -n $S; sleep 12; shot ekran1; adb shell input swipe 500 1000 500 1000 1; adb shell input swipe 500 1900 500 500 500; sleep 2; shot ekran2
adb shell am start -n $S >/dev/null; adb shell input keyevent HOME; adb shell am broadcast -n $P/.battery.BatteryWidgetProvider -a $P.battery.FIX --ei way -1; sleep 2
echo "== prefs"; adb shell cat /data/data/$P/shared_prefs/battery_widget.xml | cut -c1-500
echo "== hatalar"; adb logcat -d | grep "FATAL\|BatteryHealth" -A8 | head -60
