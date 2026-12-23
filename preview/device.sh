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

ui(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml | tr '>' '\n' | grep -o 'text="[^"]\+"\|package="[^"]*"' | uniq | head -${1:-24}; }
tap(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; b=$(adb shell cat /sdcard/u.xml | tr '>' '\n' | grep -i "text=\"$1\"" | head -1 | grep -o 'bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' | grep -o '[0-9]\+' | tr '\n' ' '); set -- "$1" $b; [ -z "$2" ] && { echo "BULUNAMADI $1"; return; }; echo "dokun: $1"; adb shell input tap $((($2+$4)/2)) $((($3+$5)/2)); sleep 4; }
sleep 10; adb logcat -c
for n in 1 2; do
  echo "== izinsiz acilis $n"; adb shell am start -W -n $S; sleep 5; ui 8; shot 1-izin-$n
  adb logcat -d | grep -i "ActivityTaskManager\|PermissionsActivity\|GrantPermissions\|HealthConnect" | grep -i "ozkan\|permission" | tail -12; adb logcat -c
  [ $n = 1 ] && { adb shell input keyevent HOME; sleep 2; }
done
tap "Uyku iznini aç"; echo "-- dugmeden sonra"; ui 6
tap "Get started"; ui; shot 1a
tap "Allow all"; shot 1b; tap "Allow"; sleep 4; echo "-- arka plan sorusu"; ui; shot 2-arkaplan
tap "Allow"; sleep 5; echo "-- bitti"; ui; shot 2b
adb shell dumpsys package $P | grep "permission.health.*granted"
adb shell am start -W -n $S; sleep 6; shot 3-ekran; prefs "on planda okuma"
adb shell input keyevent HOME; sleep 2; adb shell am force-stop $P; adb shell rm /data/data/$P/shared_prefs/sleep_widget.xml
echo "== arka plan: yenile"; adb shell am broadcast -n $R -a $P.sleep.REFRESH; sleep 8; prefs "yenile sonrasi"
adb shell am kill $P; sleep 1; adb shell rm /data/data/$P/shared_prefs/sleep_widget.xml; adb shell am kill $P
echo "== arka plan: 15 dakikalik is"; adb shell pidof $P; adb shell cmd jobscheduler run -f $P 7301; sleep 10; prefs "is sonrasi"
adb shell dumpsys jobscheduler $P | grep -i "JOB #\|PERIODIC\|PERSISTED" | head
echo "== hatalar"; adb logcat -d | grep -i "SleepHealth\|AndroidRuntime\|FATAL" | head -40
