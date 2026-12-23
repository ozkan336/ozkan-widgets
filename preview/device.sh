#!/bin/bash
O=../out-dev; mkdir -p $O; P=com.ozkan.widgets; S=$P/.energy.EnergyActivity
shot(){ adb exec-out screencap -p > $O/dev-$1.png; }
adb root; sleep 4; adb wait-for-device; adb shell settings put system time_12_24 24; off=$((13-10#$(date -u +%H))); [ $off -ge 0 ] && Z=Etc/GMT-$off || Z=Etc/GMT+$((-off)); adb shell cmd alarm set-timezone $Z; adb shell setprop persist.sys.timezone $Z; adb shell date
adb install -r app/build/outputs/apk/debug/app-debug.apk; adb install -r writer/build/outputs/apk/debug/writer-debug.apk
for x in SLEEP HEART_RATE RESTING_HEART_RATE HEART_RATE_VARIABILITY STEPS; do adb shell pm grant com.ozkan.sleepwriter android.permission.health.WRITE_$x; done
adb shell am start -W -n com.ozkan.sleepwriter/.Main; sleep 10; adb logcat -d | grep SLEEPTEST
echo "== izin penceresi"; adb shell am start -W -n $S; sleep 6; shot izin; adb shell input keyevent BACK; sleep 1; adb shell am force-stop $P
for x in SLEEP HEART_RATE RESTING_HEART_RATE HEART_RATE_VARIABILITY STEPS HEALTH_DATA_IN_BACKGROUND; do adb shell pm grant $P android.permission.health.READ_$x; done
adb shell am start -W -n $S; sleep 10; shot ekran1
adb shell pm grant $P android.permission.POST_NOTIFICATIONS
W=$P/.energy.EnergyWidgetProvider
desc(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; b=$(adb shell cat /sdcard/u.xml | tr '>' '\n' | grep "content-desc=\"$1\"" | head -1 | grep -o 'bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' | grep -o '[0-9]\+' | tr '\n' ' '); set -- "$1" $b; [ -z "$2" ] && { echo "BULUNAMADI $1"; return; }; echo "dokun: $1"; adb shell input tap $((($2+$4)/2)) $((($3+$5)/2)); sleep 3; }
adb shell am broadcast -n $W -a $P.energy.REFRESH; sleep 6; adb shell input keyevent HOME
echo "== is"; adb shell cmd jobscheduler run -f $P 7302; sleep 8
adb shell cmd statusbar expand-notifications; sleep 3; shot bildirim; desc "Enerjim 5 üzerinden 2"; shot bildirim2; adb shell cmd statusbar collapse
echo "== puan"; adb shell cat /data/data/$P/shared_prefs/energy_widget.xml | grep -A2 'name="ratings"' | cut -c1-80
txt(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; b=$(adb shell cat /sdcard/u.xml | tr '>' '\n' | grep -i "text=\"$1\"" | head -1 | grep -o 'bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' | grep -o '[0-9]\+' | tr '\n' ' '); set -- "$1" $b; [ -z "$2" ] && { echo "BULUNAMADI $1"; return; }; echo "dokun: $1"; adb shell input $LONG $((($2+$4)/2)) $((($3+$5)/2)); sleep 3; }
LONG=tap
adb shell am force-stop $P; adb shell am start -W -n $S >/dev/null; sleep 6; adb shell input swipe 500 1700 500 900 600; sleep 2; shot bos
txt "+ Yeni etiket"; adb shell input text "hali%ssaha"; sleep 1; shot yeni; txt "Ekle ve kaydet"
txt "+ Yeni etiket"; adb shell input text "kahve"; sleep 1; txt "Anl.k: kahve, yemek gibi"; txt "Sadece ekle"; txt "Kahve"; shot ekran2
adb shell input swipe 500 2000 500 300; sleep 2; shot ekran3
adb shell cat /data/data/$P/shared_prefs/energy_widget.xml | grep -A3 'name="tags"'
adb shell dumpsys jobscheduler | grep -E "u0a.*/730[23]" | head -4
adb shell cat /data/data/$P/shared_prefs/energy_widget.xml | grep -A3 'name="events"'
echo "== prefs"; adb shell cat /data/data/$P/shared_prefs/energy_widget.xml | cut -c1-900
echo "== hatalar"; adb logcat -d | grep "FATAL\|EnergyHealth\|EnergyWeather\|SleepHealth" -A8 | head -60
