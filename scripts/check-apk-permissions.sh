#!/usr/bin/env bash
# APK'daki izinleri listeler; kara listeden biri varsa veya APK debuggable ise FAIL eder.
set -euo pipefail
APK="$1"
BT_DIR=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
AAPT="$BT_DIR/aapt"

BLOCKED=(
  SYSTEM_ALERT_WINDOW REQUEST_INSTALL_PACKAGES QUERY_ALL_PACKAGES
  READ_SMS RECEIVE_SMS SEND_SMS READ_CALL_LOG READ_PHONE_STATE
  PACKAGE_USAGE_STATS BIND_ACCESSIBILITY_SERVICE BIND_NOTIFICATION_LISTENER_SERVICE
  BIND_DEVICE_ADMIN RECORD_AUDIO CAMERA READ_CONTACTS
  READ_EXTERNAL_STORAGE WRITE_EXTERNAL_STORAGE
)
ALLOWED=(INTERNET POST_NOTIFICATIONS VIBRATE SCHEDULE_EXACT_ALARM RECEIVE_BOOT_COMPLETED com.android.alarm.permission.SET_ALARM
  health.READ_SLEEP health.READ_HEALTH_DATA_IN_BACKGROUND
  health.READ_HEART_RATE health.READ_RESTING_HEART_RATE health.READ_HEART_RATE_VARIABILITY health.READ_STEPS)

echo "=== APK izinleri ($APK) ==="
"$AAPT" dump permissions "$APK" | tee permissions.txt
MANIFEST=$("$AAPT" dump xmltree "$APK" AndroidManifest.xml)

FAIL=0
for p in "${BLOCKED[@]}"; do
  if echo "$MANIFEST" | grep -q "android.permission.$p\""; then
    echo "::error::YASAK IZIN/SERVIS BULUNDU: android.permission.$p"
    FAIL=1
  fi
done

if "$AAPT" dump badging "$APK" | grep -q "application-debuggable"; then
  echo "::error::APK debuggable! Sadece release (debuggable=false) build'e izin var."
  FAIL=1
fi

# Beyaz listede olmayan ama yasak da olmayan izinler (kütüphanelerin eklediği zararsız normal izinler) uyarı olarak gösterilir.
grep -o "name='[^']*'" permissions.txt | sed "s/name='//;s/'//" | while read -r perm; do
  short="${perm#android.permission.}"
  ok=0
  for a in "${ALLOWED[@]}"; do [ "$short" = "$a" ] && ok=1; done
  [ $ok = 0 ] && echo "::warning::Beyaz liste disi (kutuphane kaynakli) izin: $perm"
done

if [ $FAIL = 1 ]; then
  echo "Izin kontrolu BASARISIZ."
  exit 1
fi
echo "Izin kontrolu temiz: yasak izin yok, APK debuggable degil."
