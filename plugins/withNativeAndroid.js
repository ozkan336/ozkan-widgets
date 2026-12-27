// native/android altındaki elle yazılmış Android kodunu prebuild sırasında projeye kopyalar
// ve manifest'e ekler. İzinler app.json'da durur.
//   native/android/java/**  -> android/app/src/main/java/<paket>/**
//   native/android/res/**   -> android/app/src/main/res/**
// Bileşenler:
//   TimerActivity      : görünmez aracı ekran, Saat'e zamanlayıcı gönderir (exported=false)
//   egg.EggWidgetProvider : yumurta widget'ı (Android'in kendi widget sistemi, canlı geri sayım)
//   sleep.SleepWidgetProvider : uyku borcu widget'ı; sleep.SleepActivity izin ve ayar ekranı;
//   sleep.SleepSyncJob : Health Connect'e arada bir bakan iş
//   why.WhyWidgetProvider / WhyActivity / WhySyncJob : "Yorgun musun?", aynı düzen
//   why.WhyTap : görünmez aracı ekran, ışığı bir kez ölçer ve "Claude'a sor"u açar (exported=false)
//   wave.WaveWidgetProvider / WaveActivity / WaveSyncJob : gün dalgası (zirve, dip, uyku saati), aynı düzen
const fs = require('fs');
const path = require('path');
const { withAndroidManifest, withDangerousMod, AndroidConfig } = require('expo/config-plugins');

const SRC = path.join(__dirname, '..', 'native', 'android');

function copyDir(from, to) {
  fs.mkdirSync(to, { recursive: true });
  for (const entry of fs.readdirSync(from, { withFileTypes: true })) {
    const a = path.join(from, entry.name);
    const b = path.join(to, entry.name);
    if (entry.isDirectory()) copyDir(a, b);
    else fs.copyFileSync(a, b);
  }
}

function withSources(config) {
  return withDangerousMod(config, [
    'android',
    async (cfg) => {
      const pkg = cfg.android?.package;
      if (!pkg) throw new Error('withNativeAndroid: android.package missing');
      const main = path.join(cfg.modRequest.platformProjectRoot, 'app', 'src', 'main');
      copyDir(path.join(SRC, 'java'), path.join(main, 'java', ...pkg.split('.')));
      copyDir(path.join(SRC, 'res'), path.join(main, 'res'));
      return cfg;
    },
  ]);
}

function withComponents(config) {
  return withAndroidManifest(config, (cfg) => {
    const app = AndroidConfig.Manifest.getMainApplicationOrThrow(cfg.modResults);
    app.activity = app.activity ?? [];
    app.receiver = app.receiver ?? [];

    if (!app.activity.some((a) => a.$['android:name'] === '.TimerActivity')) {
      app.activity.push({
        $: {
          'android:name': '.TimerActivity',
          'android:exported': 'false',
          'android:theme': '@android:style/Theme.Translucent.NoTitleBar',
          'android:excludeFromRecents': 'true',
          'android:noHistory': 'true',
          'android:taskAffinity': '',
        },
        'intent-filter': [
          {
            action: [{ $: { 'android:name': 'android.intent.action.VIEW' } }],
            category: [
              { $: { 'android:name': 'android.intent.category.DEFAULT' } },
              { $: { 'android:name': 'android.intent.category.BROWSABLE' } },
            ],
            data: [{ $: { 'android:scheme': 'ozkanwidgets', 'android:host': 'timer' } }],
          },
        ],
      });
    }

    if (!app.receiver.some((r) => r.$['android:name'] === '.egg.EggWidgetProvider')) {
      app.receiver.push({
        $: {
          'android:name': '.egg.EggWidgetProvider',
          'android:exported': 'false',
          'android:label': '@string/egg_widget_label',
        },
        'intent-filter': [{ action: [{ $: { 'android:name': 'android.appwidget.action.APPWIDGET_UPDATE' } }] }],
        'meta-data': [{ $: { 'android:name': 'android.appwidget.provider', 'android:resource': '@xml/egg_widget_info' } }],
      });
    }

    if (!app.receiver.some((r) => r.$['android:name'] === '.sleep.SleepWidgetProvider')) {
      app.receiver.push({
        $: {
          'android:name': '.sleep.SleepWidgetProvider',
          'android:exported': 'false',
          'android:label': '@string/sleep_widget_label',
        },
        'intent-filter': [{ action: [{ $: { 'android:name': 'android.appwidget.action.APPWIDGET_UPDATE' } }] }],
        'meta-data': [{ $: { 'android:name': 'android.appwidget.provider', 'android:resource': '@xml/sleep_widget_info' } }],
      });
    }

    if (!app.activity.some((a) => a.$['android:name'] === '.sleep.SleepActivity')) {
      app.activity.push({
        $: {
          'android:name': '.sleep.SleepActivity',
          'android:exported': 'false',
          'android:label': '@string/sleep_widget_label',
          'android:theme': '@android:style/Theme.DeviceDefault.NoActionBar',
          'android:launchMode': 'singleTask',
          'android:taskAffinity': '',
          'android:excludeFromRecents': 'true',
        },
      });
    }

    if (!app.receiver.some((r) => r.$['android:name'] === '.why.WhyWidgetProvider')) {
      app.receiver.push({
        $: {
          'android:name': '.why.WhyWidgetProvider',
          'android:exported': 'false',
          'android:label': '@string/why_widget_label',
        },
        'intent-filter': [{ action: [{ $: { 'android:name': 'android.appwidget.action.APPWIDGET_UPDATE' } }] }],
        'meta-data': [{ $: { 'android:name': 'android.appwidget.provider', 'android:resource': '@xml/why_widget_info' } }],
      });
    }

    if (!app.activity.some((a) => a.$['android:name'] === '.why.WhyActivity')) {
      app.activity.push({
        $: {
          'android:name': '.why.WhyActivity',
          'android:exported': 'false',
          'android:label': '@string/why_widget_label',
          'android:theme': '@android:style/Theme.DeviceDefault.NoActionBar',
          'android:launchMode': 'singleTask',
          'android:taskAffinity': '',
          'android:excludeFromRecents': 'true',
        },
      });
    }

    if (!app.receiver.some((r) => r.$['android:name'] === '.wave.WaveWidgetProvider')) {
      app.receiver.push({
        $: {
          'android:name': '.wave.WaveWidgetProvider',
          'android:exported': 'false',
          'android:label': '@string/wave_widget_label',
        },
        'intent-filter': [{ action: [{ $: { 'android:name': 'android.appwidget.action.APPWIDGET_UPDATE' } }] }],
        'meta-data': [{ $: { 'android:name': 'android.appwidget.provider', 'android:resource': '@xml/wave_widget_info' } }],
      });
    }

    if (!app.activity.some((a) => a.$['android:name'] === '.wave.WaveActivity')) {
      app.activity.push({
        $: {
          'android:name': '.wave.WaveActivity',
          'android:exported': 'false',
          'android:label': '@string/wave_widget_label',
          'android:theme': '@android:style/Theme.DeviceDefault.NoActionBar',
          'android:launchMode': 'singleTask',
          'android:taskAffinity': '',
          'android:excludeFromRecents': 'true',
        },
      });
    }

    if (!app.activity.some((a) => a.$['android:name'] === '.why.WhyTap')) {
      app.activity.push({
        $: {
          'android:name': '.why.WhyTap',
          'android:exported': 'false',
          'android:theme': '@android:style/Theme.Translucent.NoTitleBar',
          'android:excludeFromRecents': 'true',
          'android:noHistory': 'true',
          'android:taskAffinity': '',
        },
      });
    }

    // Health Connect, izin ekranındaki "veri nasıl kullanılıyor" bağlantısı olmayan app'e izin vermez.
    // Bu takma adı sadece sistem çağırabilir (START_VIEW_PERMISSION_USAGE).
    app['activity-alias'] = app['activity-alias'] ?? [];
    if (!app['activity-alias'].some((a) => a.$['android:name'] === '.sleep.HealthPermissionUsage')) {
      app['activity-alias'].push({
        $: {
          'android:name': '.sleep.HealthPermissionUsage',
          'android:targetActivity': '.sleep.SleepActivity',
          'android:exported': 'true',
          'android:permission': 'android.permission.START_VIEW_PERMISSION_USAGE',
        },
        'intent-filter': [
          {
            action: [{ $: { 'android:name': 'android.intent.action.VIEW_PERMISSION_USAGE' } }],
            category: [{ $: { 'android:name': 'android.intent.category.HEALTH_PERMISSIONS' } }],
          },
        ],
      });
    }

    // Dalga ekranındaki "Senkronize et" Google Health'i açar. İzin değildir: sadece bu tek app'in kurulu olduğunu görebiliriz.
    const manifest = cfg.modResults.manifest;
    manifest.queries = manifest.queries ?? [];
    if (!manifest.queries.some((q) => (q.package ?? []).some((p) => p.$['android:name'] === 'com.fitbit.FitbitMobile'))) {
      manifest.queries.push({ package: [{ $: { 'android:name': 'com.fitbit.FitbitMobile' } }] });
    }

    app.service = app.service ?? [];
    if (!app.service.some((x) => x.$['android:name'] === '.sleep.SleepSyncJob')) {
      app.service.push({
        $: {
          'android:name': '.sleep.SleepSyncJob',
          'android:exported': 'false',
          'android:permission': 'android.permission.BIND_JOB_SERVICE',
        },
      });
    }
    if (!app.service.some((x) => x.$['android:name'] === '.why.WhySyncJob')) {
      app.service.push({
        $: {
          'android:name': '.why.WhySyncJob',
          'android:exported': 'false',
          'android:permission': 'android.permission.BIND_JOB_SERVICE',
        },
      });
    }
    if (!app.service.some((x) => x.$['android:name'] === '.wave.WaveSyncJob')) {
      app.service.push({
        $: {
          'android:name': '.wave.WaveSyncJob',
          'android:exported': 'false',
          'android:permission': 'android.permission.BIND_JOB_SERVICE',
        },
      });
    }
    return cfg;
  });
}

module.exports = function withNativeAndroid(config) {
  return withSources(withComponents(config));
};
