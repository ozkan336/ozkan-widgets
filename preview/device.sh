#!/bin/bash
O=../out-dev; mkdir -p $O; P=com.ozkan.widgets; S=$P/.energy.EnergyActivity
shot(){ adb exec-out screencap -p > $O/dev-$1.png; }
adb root; sleep 4; adb wait-for-device; adb shell settings put system time_12_24 24; adb shell cmd alarm set-timezone Europe/Istanbul; adb shell setprop persist.sys.timezone Europe/Istanbul
adb install -r app/build/outputs/apk/debug/app-debug.apk; adb install -r writer/build/outputs/apk/debug/writer-debug.apk
for x in SLEEP HEART_RATE RESTING_HEART_RATE HEART_RATE_VARIABILITY STEPS; do adb shell pm grant com.ozkan.sleepwriter android.permission.health.WRITE_$x; done
adb shell am start -W -n com.ozkan.sleepwriter/.Main; sleep 10; adb logcat -d | grep SLEEPTEST
echo "== izin penceresi"; adb shell am start -W -n $S; sleep 6; shot izin; adb shell input keyevent BACK; sleep 1; adb shell am force-stop $P
for x in SLEEP HEART_RATE RESTING_HEART_RATE HEART_RATE_VARIABILITY STEPS HEALTH_DATA_IN_BACKGROUND; do adb shell pm grant $P android.permission.health.READ_$x; done
adb shell am start -W -n $S; sleep 10; shot ekran1
adb shell am broadcast -n $P/.energy.EnergyWidgetProvider -a $P.energy.RATE --ei value 4; sleep 2
adb shell am broadcast -n $P/.energy.EnergyWidgetProvider -a $P.energy.REFRESH; sleep 6
adb shell am force-stop $P; adb shell am start -W -n $S; sleep 6; shot ekran2; adb shell input swipe 500 2000 500 300; sleep 2; shot ekran3; adb shell input swipe 500 2000 500 300; sleep 2; shot ekran4
echo "== prefs"; adb shell cat /data/data/$P/shared_prefs/energy_widget.xml | cut -c1-900
echo "== hatalar"; adb logcat -d | grep "FATAL\|EnergyHealth\|EnergyWeather\|SleepHealth" -A8 | head -60
