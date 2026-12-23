#!/bin/bash
# Sanal telefonda gerçek Health Connect denemesi
O=../out-dev; mkdir -p $O; P=com.ozkan.widgets; R=$P/.sleep.SleepWidgetProvider; S=$P/.sleep.SleepActivity
shot(){ adb exec-out screencap -p > $O/dev-$1.png; }
prefs(){ echo "== $1"; adb shell cat /data/data/$P/shared_prefs/sleep_widget.xml; }
adb root; sleep 4; adb wait-for-device; adb shell settings put system time_12_24 24
adb install -r app/build/outputs/apk/debug/app-debug.apk; adb install -r writer/build/outputs/apk/debug/writer-debug.apk
adb shell pm grant com.ozkan.sleepwriter android.permission.health.WRITE_SLEEP; adb logcat -c
adb shell am start -W -n com.ozkan.sleepwriter/.Main; sleep 8; adb shell input keyevent HOME
adb logcat -d -s SLEEPTEST
echo "== izinsiz acilis"; adb shell am start -W -n $S; sleep 8; shot 1-izin
adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb shell cat /sdcard/u.xml | grep -o 'text="[^"]\+"' | head -30
adb shell am force-stop $P; adb shell pm grant $P android.permission.health.READ_SLEEP
echo "== sadece READ_SLEEP"; adb shell am start -W -n $S; sleep 8; shot 2-arkaplan
adb shell uiautomator dump /sdcard/u.xml >/dev/null; adb shell cat /sdcard/u.xml | grep -o 'text="[^"]\+"' | head -30
adb shell am force-stop $P; adb shell pm grant $P android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND
adb shell am start -W -n $S; sleep 6; shot 3-ekran; prefs "on planda okuma"
adb shell input keyevent HOME; sleep 2; adb shell am force-stop $P; adb shell rm /data/data/$P/shared_prefs/sleep_widget.xml
echo "== arka plan: yenile"; adb shell am broadcast -n $R -a $P.sleep.REFRESH; sleep 8; prefs "yenile sonrasi"
adb shell am kill $P; sleep 1; adb shell rm /data/data/$P/shared_prefs/sleep_widget.xml; adb shell am kill $P
echo "== arka plan: 15 dakikalik is"; adb shell pidof $P; adb shell cmd jobscheduler run -f $P 7301; sleep 10; prefs "is sonrasi"
adb shell dumpsys jobscheduler $P | grep -i "JOB #\|PERIODIC\|PERSISTED" | head
echo "== hatalar"; adb logcat -d | grep -i "SleepHealth\|AndroidRuntime\|FATAL" | head -40
