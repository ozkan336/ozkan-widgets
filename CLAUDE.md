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
  ("Yorgun musun?" widget'ı; Özkan 23 Aralık 2026'da eski enerji widget'ı için dördünü de onayladı, widget 25 Aralık'ta değişti.)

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
    `native/gen_sleep_layouts.py` ile üretilir. "Senkronize et" satırı (`SyncRow`) bu ekranla dalga ekranında ortaktır;
    uzun ve büyük boydaki yenile simgesi de gece eksikse aynı yoldan Google Health'i açar.
  - **"Yorgun musun?" widget'ı native'dir** (`native/android/java/why/`): eski enerji widget'ının yerini aldı. Akinator gibi
    iki kart gösterir (en az 2, en çok 5), sonunda olası sebep + tek öneri söyler. Yapay zekâ yok.
    `WhyModel` saf Java'dır (Android yok, düz `javac` ile test edilir). Sebepler, kartlar ve ağırlıklar
    `native/gen_why_tables.py` içindedir ve `WhyTables.java`'yı üretir; ağırlıklar elle verilmiş tahmindir, ölçüm değildir.
    Cümleler `WhyText`, adımlar `WhyFlow`, saklama `WhyStore` (`why_widget` tercihleri), ekran `WhyActivity`.
    5 boy x 2 düzen, `native/gen_why_layouts.py` ile üretilir. `WhyTap` görünmez ekrandır: ışığı okur
    (arka plandaki app sensörü okuyamaz) ve Claude'u açar.
    - PUAN, skor, seri, etiket düğmesi ve bildirimle soru KOYMA: denendi, Özkan saçma ve kalabalık buldu.
    - Dil "olabilir" dilidir, yüzde yazılmaz. Nabız ve HRV sebep seçmez, sadece not düşer. Eksik veri "hayır" sayılmaz.
    - Sebep ve kart anahtarlarını (`uykusuz`, `suphe` gibi) değiştirme, eski kayıtlar bozulur.
    - Veri kaynağı (Özkan'ın kararı, 25 Aralık 2026): uyku sadece Fitbit'ten; gece HRV, dinlenik nabız ve gündüz HRV
      Huawei'den (Gadgetbridge ya da Health Sync; 26 Aralık 2026'da Gadgetbridge'e geçiyor). Huawei'nin olmadığı gün Fitbit'inki kullanılır ama sadece kendi ortalamasıyla kıyaslanır.
      Stres hiçbir yerden okunmaz.
    - Ekran süresi kabadır (15 dakikada bir "ekran açık mı"): PACKAGE_USAGE_STATS kara listede.
  - **Gün dalgası widget'ı native'dir** (`native/android/java/wave/`): Rise'ın enerji takvimi. 26 Aralık 2026'da pil widget'ının yerini aldı:
    Özkan pili sevmedi ve nabız/HRV verisine güvenmedi, istediği Rise'daki zirve ve dip dalgasıydı. Pili, puanı veya yüzdeyi geri getirme.
    `WaveModel` saf Java'dır (düz `javac` ile test edilir). Veri: Fitbit uykusu (`SleepBridge`) ve adım (`WaveHealth`, tek uygulamadan, önce Fitbit).
    Adımı Özkan istedi (26 Aralık 2026), READ_STEPS izni zaten vardı. Nabız/HRV okunmaz, ışık arka planda okunamaz. `WaveClock` yayınlanmış vücut saati modelidir
    (Jewett 1999, ışık yerine adım: Huang 2021); adımı olan 5 gün yoksa saat SAFTE'nin kendi uyku kuralından gelir. Eğriyi `WaveSafte` çizer: Rise'ın
    üstüne kurulu olduğunu söylediği SAFTE modeli (US7207938B2, süresi dolmuş). İkisinin de sabitlerini elleme. Dilimler (mahmurluk, zirve, dip, 2. zirve,
    yavaşlama, uyku) eğrinin tepelerinden çıkar, elle konmaz; geç kalkınca sabah zirvesi "uykuda geçti" olabilir. Az uyuyunca alçalır. Tahmindir, ölçüm değil.
    Fitbit gecesi gecikince: her zamanki kalkışa 1 saat kala bugünün tahmini çizilir ("tahmini" yazar), daha erken sabah "Fitbit bekleniyor / Günaydın" yazar.
    Ekrandaki "Senkronize et" (Özkan istedi, 27 Aralık 2026) gece gelmediyse Google Health'i açar, çünkü Health Connect'e o yazar, biz yazdıramayız; dönünce 5 saniyede bir bakılır.
    Açabilmek için manifest'te tek app'lik `<queries>` var (`com.fitbit.FitbitMobile`); izin değildir, başka app ekleme, QUERY_ALL_PACKAGES'a çevirme.
    Widget'ın üstüne soru, düğme, skor koyma. Görünüm Özkan'ın uzun uzun seçtiği tasarımdır (26 Aralık 2026), sormadan değiştirme: lacivert zemin (`wave_ground`), sol köşeden dilimin
    renginde ışık (zirve sarı turuncu ağırlıklı ve en canlı, dip mercan, uyku mor), kenardan kenara eğri, çizginin altında ışığı geçiren iki yakın ton, sadece içinde olunan
    dilimin çizgisi parlak, altta ad + başlangıç + bitiş alt alta. Dilimlerin arasına çizgi/boşluk/yuvarlatma koyma, sağ üste ikinci bilgi koyma. Biçim ve renkler `WaveShape`
    (saf Java), çizim `WaveDraw`. İki resim: `wave_glow` tam boy, `wave_chart` alta yaslı ve yüksekliği dp olarak verilir (esnetme, nokta ve yazı ezilir). Nokta 5 dakikada bir,
    telefonu uyandırmayan alarmla (`TICK`, RTC) ilerler; `WaveSyncJob` ~15 dakikada bir yeni geceye bakar. 5 düzen, `native/gen_wave_layouts.py`.
  - Honor launcher'ı hücreyi olduğundan ~%10 yüksek bildirir; bildirilen ölçüye göre resim çizen
    widget alttan üstten kesilir. Native layout'ta match_parent + ağırlık + autoSize kullan,
    yazıya wrap_content yükseklik güvenme.
  - Sağlık verisi (uyku, nabız, HRV, adım, yorgunluk cevapları) telefonda kalır: ağa, log'a veya repoya yazılmaz.
    Tek istisna "Claude'a sor": mesaj Claude'da hazır açılır, sadece Özkan gönderirse gider.
  - RemoteViews'ta bir layout'ta olmayan bir view id'sine dokunmak widget'ı bozar:
    Java'nın dokunduğu her id, o boyutun layout'unda olmalı.
  - Kütüphane (`react-native-android-widget`) widget'ları resim olarak çizer; saniye saniye
    akan sayaç, durum geçişleri gerekiyorsa native yaz.
- Expo API'leri her SDK'da değişir; `AGENTS.md`'deki talimata uy, ezberden yazma.
