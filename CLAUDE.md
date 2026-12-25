# Özkan Widgets — Claude için kural kitabı

Bu repo Özkan'ın **kişisel Android widget uygulaması**dır (Expo + TypeScript +
`react-native-android-widget`). Özkan yazılımcı değil; telefondan açılan Claude
oturumları bu repoyu düzenler. Aşağıdaki kurallar pazarlık konusu değildir.

## Neden bu kadar katı?
Özkan'ın bankası önceki bir uygulamasını virüs sanıp engelledi. Bankacılık
uygulamaları; overlay, erişilebilirlik servisi, SMS, bildirim okuma gibi izinleri
olan uygulamaları zararlı yazılım olarak işaretler. Bu app'in izin listesi bu
yüzden minimum tutulur.

## İzin BEYAZ listesi (sadece bunlar)
`app.json > expo.android.permissions`:
- INTERNET
- POST_NOTIFICATIONS
- VIBRATE
- SCHEDULE_EXACT_ALARM
- RECEIVE_BOOT_COMPLETED
- com.android.alarm.permission.SET_ALARM (Saat uygulamasında zamanlayıcı başlatmak için; Özkan onayladı)
- android.permission.health.READ_SLEEP (uyku borcu widget'ı, Health Connect'ten sadece uyku; Özkan 23 Aralık 2026'da onayladı)
- android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND (aynı widget app kapalıyken yenilensin diye; aynı gün onayladı)
- android.permission.health.READ_HEART_RATE, READ_RESTING_HEART_RATE, READ_HEART_RATE_VARIABILITY, READ_STEPS
  (enerji widget'ı; Özkan 23 Aralık 2026'da dördünü de onayladı. Pil widget'ı da aynılarını kullanır)

Health Connect'ten başka veri türü (kilo, SpO2, sıcaklık vb.) okumak da yeni izindir: önce sor.

**Yeni izin eklemek YASAK.** Bir özellik yeni izin gerektiriyorsa kod yazmadan
ÖNCE Özkan'a sor; izni, nedenini ve bankanın bunu nasıl görebileceğini açıkla.

## İzin KARA listesi (asla, hiçbir şekilde)
`app.json > expo.android.blockedPermissions` içinde tutulur, buradan ÇIKARILMAZ:
SYSTEM_ALERT_WINDOW, REQUEST_INSTALL_PACKAGES, QUERY_ALL_PACKAGES, READ_SMS,
RECEIVE_SMS, SEND_SMS, READ_CALL_LOG, READ_PHONE_STATE, PACKAGE_USAGE_STATS,
BIND_ACCESSIBILITY_SERVICE, BIND_NOTIFICATION_LISTENER_SERVICE, BIND_DEVICE_ADMIN,
RECORD_AUDIO, CAMERA, READ_CONTACTS, READ_EXTERNAL_STORAGE, WRITE_EXTERNAL_STORAGE.

Ayrıca **asla eklenmeyecekler**: erişilebilirlik servisi (AccessibilityService),
ekran üstü çizim / overlay, bildirim dinleyici (NotificationListenerService),
cihaz yöneticisi (DeviceAdminReceiver). Bunları dolaylı ekleyen bir kütüphane de
eklenmez. Yeni npm paketi eklemeden önce manifestine bak.

CI (`scripts/check-apk-permissions.sh`) bitmiş APK'yı tarar: kara listeden bir
şey bulursa ya da APK debuggable ise build FAIL olur. Bu kontrolü gevşetme,
atlama veya silme.

## Build kuralları
- **Sadece release build.** `debuggable=false` (`plugins/withReleaseSigning.js`).
  Debug APK üretilmez, dağıtılmaz.
- İmza anahtarı GitHub Secrets'tadır: `ANDROID_KEYSTORE_BASE64`,
  `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`.
  Keystore, şifreler, `.jks`, base64 dosyaları **asla commit edilmez**.
  Keystore'u değiştirme/yeniden üretme: telefondaki app güncellenemez hale gelir.
- `android/` ve `ios/` klasörleri üretilir (prebuild), commit edilmez. Native
  değişiklikler config plugin ile yapılır.
- versionCode = GitHub Actions run number (otomatik, `app.config.ts`).
- Paket adı `com.ozkan.widgets` değişmez.

## Değişiklik akışı
1. Değişikliği yap, `npx tsc --noEmit` temiz olsun.
2. `main`'e commit + push.
3. GitHub Actions (`.github/workflows/android-release.yml`): npm ci → expo
   prebuild → imzalı `assembleRelease` → izin kontrolü → APK otomatik olarak
   yeni bir GitHub Release'e yüklenir (`v1.0.<run_number>`).
4. Özkan telefondan Releases sayfasından APK'yı indirip kurar.
5. Build kırmızıysa düzelt ve tekrar push et; Özkan'a yeşil olduğunu ve Release
   linkini söyle.

## Proje yapısı
- `App.tsx` — app ekranı (bildirim izni, test bildirimi + titreşim)
- `index.ts` — app + widget task handler kaydı
- `src/widgets/` — widget bileşenleri ve `widget-task-handler.tsx`
- Yeni widget: `src/widgets/` altına bileşen ekle, `widget-task-handler.tsx`'teki
  `nameToWidget`'a kaydet, `app.json`'daki `react-native-android-widget`
  plugin'inin `widgets` listesine ekle.
- **Native kod:** `native/android/java/**` ve `native/android/res/**`, prebuild'de
  `plugins/withNativeAndroid.js` ile projeye kopyalanır ve manifest'e eklenir.
  - `TimerActivity` (exported=false): görünmez aracı ekran, Saat'e SET_TIMER gönderir.
    JS widget'ları `OPEN_URI` ile `ozkanwidgets://timer?s=<saniye>&m=<etiket>` açarak kullanır
    (30–1800 sn).
  - **Yumurta widget'ı native'dir** (`native/android/java/egg/`): Android'in kendi widget
    sistemi + RemoteViews; canlı geri sayım için Chronometer, durum SharedPreferences'ta,
    boyuta göre 5 düzen (FLAT/SMALL/WIDE/TALL/LARGE). Layout'ların çoğu
    `native/gen_layouts.py` ile üretilir; layout değiştirirsen script'i güncelleyip çalıştır.
  - **Uyku borcu widget'ı native'dir** (`native/android/java/sleep/`): `SleepHealth` Health Connect'i
    okur (Android 14+ sistem API'si, kütüphane yok), `SleepStore` 14 gecelik borcu hesaplar,
    `SleepSyncJob` ~15 dakikada bir bakar, `SleepActivity` izin + ayar ekranı. 8 düzen,
    `native/gen_sleep_layouts.py` ile üretilir.
  - **Enerji widget'ı native'dir** (`native/android/java/energy/`): `EnergyModel` saf Java'dır (Android yok, düz
    `javac` ile test edilir): uyku modelinin eğrisi + günün düzeltmeleri + 1-5 puanlardan öğrenme.
    `EnergyHealth` nabız/HRV/adımı, `EnergyWeather` Çerkezköy havasını okur (Open-Meteo'ya sadece sabit koordinat
    gider), uykuyu `sleep/SleepBridge` verir. Puanlar `energy_widget` tercihlerinde `ad=değer` olarak durur:
    `EnergyModel.KEY` adlarını değiştirme, eski puanlar bozulur. 8 düzen, `native/gen_energy_layouts.py`.
    Etiketleri Özkan `EnergyActivity`'de kendi yazar (en çok 24; `tags` ve `events` tercihleri, öğrenmede her seferinde
    yeniden hesaplanır). Widget'a etiket düğmesi KOYMA: denendi, kalabalık buldu. `EnergyAsk` günde 4 kez bildirimle puan sorar, saatlemeyi 15 dakikalık iş yapar (alarm yok).
    Ekran süresi bilerek yok: PACKAGE_USAGE_STATS kara listede.
  - **Pil widget'ı native'dir** (`native/android/java/battery/`): Garmin Body Battery benzeri. `BatteryModel` saf Java'dır (düz `javac` ile
    test edilir): son 9 gün 15 dakikalık dilimlerle baştan oynatılır, uyku doldurur, nabız ve hareket boşaltır, her şey Özkan'ın kendi
    ortalamasına göre. Kaynak kararı Özkan'ın (25 Aralık 2026), değiştirme: uyku sadece Fitbit; nabız, dinlenik nabız, gece ve gündüz HRV
    Huawei (Health Sync); Huawei'nin uyku ve stres verisi alınmaz. Fitbit nabzı/HRV'si sadece Huawei boşsa ve kendi ortalamasıyla.
    Puan İSTEMEZ: tek girdi "Daha doluyum / Daha boşum" (`fixes`). İzinler enerji widget'ıyla ortak. 8 düzen, `native/gen_battery_layouts.py`.
  - Honor launcher'ı hücreyi olduğundan ~%10 yüksek bildirir; bildirilen ölçüye göre resim çizen
    widget alttan üstten kesilir. Native layout'ta match_parent + ağırlık + autoSize kullan,
    yazıya wrap_content yükseklik güvenme.
  - Sağlık verisi (uyku, nabız, HRV, adım, enerji puanları) telefonda kalır: ağa, log'a veya repoya yazılmaz.
  - RemoteViews'ta bir layout'ta olmayan bir view id'sine dokunmak widget'ı bozar:
    Java'nın dokunduğu her id, o boyutun layout'unda olmalı.
  - Kütüphane (`react-native-android-widget`) widget'ları resim olarak çizer; saniye saniye
    akan sayaç, durum geçişleri gerekiyorsa native yaz.
- Expo API'leri her SDK'da değişir; `AGENTS.md`'deki talimata uy, ezberden yazma.
