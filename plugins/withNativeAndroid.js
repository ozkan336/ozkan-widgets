// native/android altındaki elle yazılmış Android kodunu prebuild sırasında projeye kopyalar
// ve manifest'e ekler. Yeni izin EKLEMEZ.
//   native/android/java/**  -> android/app/src/main/java/<paket>/**
//   native/android/res/**   -> android/app/src/main/res/**
// Bileşenler:
//   TimerActivity      : görünmez aracı ekran, Saat'e zamanlayıcı gönderir (exported=false)
//   egg.EggWidgetProvider : yumurta widget'ı (Android'in kendi widget sistemi, canlı geri sayım)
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
    return cfg;
  });
}

module.exports = function withNativeAndroid(config) {
  return withSources(withComponents(config));
};
