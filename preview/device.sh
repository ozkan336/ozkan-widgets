#!/bin/bash
O=../out-dev; mkdir -p $O; P=com.ozkan.widgets; S=$P/.why.WhyActivity; H=$P/.why.Host
shot(){ adb exec-out screencap -p > $O/dev-$1.png; }
adb root; sleep 4; adb wait-for-device; adb shell settings put system time_12_24 24; off=$((15-10#$(date -u +%H))); [ $off -ge 0 ] && Z=Etc/GMT-$off || Z=Etc/GMT+$((-off)); adb shell cmd alarm set-timezone $Z; adb shell setprop persist.sys.timezone $Z; adb shell date
adb install -r app/build/outputs/apk/debug/app-debug.apk
for f in fitbit huawei; do adb install -r writer/build/outputs/apk/$f/debug/writer-$f-debug.apk; done
for w in com.test.fitbit com.test.healthsync; do for x in SLEEP HEART_RATE RESTING_HEART_RATE HEART_RATE_VARIABILITY STEPS; do adb shell pm grant $w android.permission.health.WRITE_$x; done; adb shell am start -W -n $w/com.ozkan.sleepwriter.Main; sleep 12; done; adb logcat -d | grep SLEEPTEST
echo "== eski enerji verisi"; adb shell "mkdir -p /data/data/$P/shared_prefs; echo '<map/>' > /data/data/$P/shared_prefs/energy_widget.xml; chown -R \$(stat -c %u:%g /data/data/$P) /data/data/$P/shared_prefs"
echo "== izin"; adb shell am start -W -n $S; sleep 6; shot 01-izin; adb shell input keyevent BACK; sleep 1; adb shell am force-stop $P; adb shell ls /data/data/$P/shared_prefs
for x in SLEEP HEART_RATE RESTING_HEART_RATE HEART_RATE_VARIABILITY STEPS HEALTH_DATA_IN_BACKGROUND; do adb shell pm grant $P android.permission.health.READ_$x; done
adb shell am start -W -n $S; sleep 14; shot 02-ekran; adb shell input swipe 500 2000 500 500; sleep 2; shot 03-ekran-alt
adb shell input keyevent HOME; adb shell appwidget grantbind --package $P --user 0; adb shell am start -W -n $H; sleep 5; shot 04-widget; adb logcat -d | grep HOSTTEST
adb emu sensor set light 37
dump(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml | tr '>' '\n' | grep -o 'text="[^"]\+"' | head -${1:-6} | tr '\n' ' '; echo; }
txt(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; b=$(adb shell cat /sdcard/u.xml | tr '>' '\n' | grep "text=\"$1\"" | head -1 | grep -o 'bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' | grep -o '[0-9]\+' | tr '\n' ' '); set -- "$1" $b; [ -z "$2" ] && { echo "BULUNAMADI $1"; return 1; }; echo "dokun: $1"; adb shell input tap $((($2+$4)/2)) $((($3+$5)/2)); sleep 3; }
step(){ adb shell cat /data/data/$P/shared_prefs/why_widget.xml | grep '"step"' | sed 's/&quot;/"/g' | cut -c1-420; }
echo "== yorgunum"; txt Yorgunum; shot 05-kart1; dump; step
n=6; for i in 1 2 3 4 5; do txt "İkisi de değil" || break; dump; shot 0$n-kart; n=$((n+1)); done; step
shot 12-sonuc; echo "== yeniden, geri"; txt Yeniden; dump; txt Yorgunum; txt Geri; dump
echo "== iyiyim"; txt İyiyim; dump; shot 13-iyi1; txt "Hep oturdum"; dump; txt "İkisi de değil"; dump; shot 14-iyi2
echo "== claude"; txt Yeniden; txt Yorgunum; for i in 1 2 3 4 5; do txt "Uykum var" && continue; txt "İkisi de değil" || break; done; dump 9; shot 15-sonuc2
txt "Claude'a sor"; sleep 6; shot 16-claude; adb shell dumpsys activity activities | grep -m3 "claude.ai" | cut -c1-300; adb logcat -d | grep "START u0.*claude.ai" | tail -1 | cut -c1-400
echo "== sonradan sorma"; adb shell am force-stop com.android.chrome; adb shell am start -W -n $H >/dev/null; sleep 3
adb shell am force-stop $P; adb shell "sed -i -E 's/(&quot;at&quot;:)([0-9]+)([0-9]{8})/\1\2\3/' /data/data/$P/shared_prefs/why_widget.xml"; NOW=$(adb shell date +%s); adb shell date @$((NOW+3900)); adb shell am start -W -n $H >/dev/null; sleep 5; shot 17-sonradan; dump; txt "İyi geldi"; dump; shot 18-bitti
echo "== is"; adb shell cmd jobscheduler run -f $P 7402; sleep 10; adb shell am start -W -n $S; sleep 6; shot 19-ekran-son; adb shell input swipe 500 2000 500 400; sleep 2; shot 20-ekran-son2; adb shell input swipe 500 2000 500 400; sleep 2; shot 21-ekran-son3
adb shell dumpsys jobscheduler | grep -E "u0a.*/740[23]" | head -4
echo "== prefs"; adb shell cat /data/data/$P/shared_prefs/why_widget.xml | sed 's/&quot;/"/g' | cut -c1-1200; adb shell cat /data/data/$P/shared_prefs/sleep_widget.xml | grep "nights\|fitbit" | cut -c1-300
echo "== hatalar"; adb logcat -d | grep "FATAL\|WhyHealth\|WhyWeather\|SleepHealth\|AndroidRuntime\|RemoteViews" -A8 | head -80
