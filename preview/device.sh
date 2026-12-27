#!/bin/bash
O=../out-dev; mkdir -p $O; P=com.ozkan.widgets; S=$P/.wave.WaveActivity
adb(){ timeout 60 /usr/bin/env adb "$@"; }
shot(){ adb exec-out screencap -p > $O/dev-$1.png; }
adb root; sleep 4; adb wait-for-device; adb shell settings put system time_12_24 24; off=$((15-10#$(date -u +%H))); [ $off -ge 0 ] && Z=Etc/GMT-$off || Z=Etc/GMT+$((-off)); adb shell cmd alarm set-timezone $Z; adb shell setprop persist.sys.timezone $Z; adb shell date
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell settings put global hide_error_dialogs 1; sleep 25
adb install -r writer/build/outputs/apk/fitbit/debug/writer-fitbit-debug.apk
for k in 1 2 3 4 5 6; do [ "$(adb shell date +%H | tr -d "\r")" = 15 ] && break; adb shell cmd alarm set-timezone $Z; adb shell setprop persist.sys.timezone $Z; sleep 3; done; adb shell date
for x in SLEEP HEART_RATE RESTING_HEART_RATE HEART_RATE_VARIABILITY STEPS; do adb shell pm grant test.fitbit.writer android.permission.health.WRITE_$x; done
adb shell am start -W -n test.fitbit.writer/com.ozkan.sleepwriter.Main --ez skip true; sleep 10; adb logcat -d | grep SLEEPTEST
for x in SLEEP HEALTH_DATA_IN_BACKGROUND STEPS; do adb shell pm grant $P android.permission.health.READ_$x; done
adb shell pm disable-user --user 0 com.google.android.apps.nexuslauncher; sleep 3
adb shell am force-stop test.fitbit.writer
adb shell am start -W -n $S; sleep 10; shot bekliyor
adb shell uiautomator dump /sdcard/u.xml; B=$(adb shell cat /sdcard/u.xml | grep -o 'text="Senkronize et"[^>]*bounds="[^"]*"' | grep -o '\[[0-9,]*\]\[[0-9,]*\]'); echo "== dugme $B"; XY=$(echo $B | tr -c '0-9' ' ' | awk '{print int(($1+$3)/2), int(($2+$4)/2)}')
echo "== dokunus $XY"; adb logcat -c; adb shell input tap $XY; sleep 6; shot dokundu; adb logcat -d | grep "START u0\|WaveActivity\|Background activity" -A3 | head -30; echo "== acilan"; adb shell dumpsys activity activities | grep -m1 ResumedActivity; adb shell dumpsys jobscheduler | grep -m2 "7308"
adb shell input keyevent BACK; sleep 14; adb shell dumpsys activity activities | grep -m1 ResumedActivity; echo "== uyku"; adb shell cat /data/data/$P/shared_prefs/sleep_widget.xml | grep "fitbit_\|read_"
shot ekran1; adb shell input swipe 500 1500 500 1150 600; sleep 2; shot ekran2
for i in 1 2 3 4 5; do adb shell input swipe 500 1900 500 500 250; adb shell input swipe 500 500 500 1900 250; done; sleep 2; echo "== kaydirma"; adb shell pidof $P; adb shell dumpsys gfxinfo $P | grep "Total frames\|Janky"
adb shell input swipe 500 1900 500 500 500; sleep 2; shot ekran3
adb shell am broadcast -n $P/.wave.WaveWidgetProvider -a $P.wave.TICK; sleep 1
echo "== prefs"; adb shell cat /data/data/$P/shared_prefs/wave_widget.xml | cut -c1-400; adb shell pm revoke $P android.permission.health.READ_STEPS; sleep 1; adb shell am start -W -n $S; sleep 5; shot adimsiz
echo "== hatalar"; adb logcat -d | grep "FATAL\|SleepHealth\|WaveHealth" -A8 | head -60
