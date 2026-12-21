// Widget'tan Saat uygulamasında zamanlayıcı başlatır.
// Widget "ozkanwidgets://timer?s=405&m=Kayısı" linkini açar (OPEN_URI); bu link sadece
// bu app'in içindeki görünmez TimerActivity'ye gider (exported=false, dışarıdan çağrılamaz).
// TimerActivity, SET_ALARM izniyle Saat'e SET_TIMER gönderir ve hemen kapanır.
// Yeni izin eklemez: SET_ALARM zaten beyaz listede.
const fs = require('fs');
const path = require('path');
const { withAndroidManifest, withDangerousMod, AndroidConfig } = require('expo/config-plugins');

const ACTIVITY_NAME = '.TimerActivity';

const javaSource = (pkg) => `package ${pkg};

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.AlarmClock;
import android.widget.Toast;

/** Widget'tan gelen linki Saat uygulamasına zamanlayıcı olarak iletir, ekranda hiçbir şey göstermez. */
public class TimerActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            Uri uri = getIntent() != null ? getIntent().getData() : null;
            int seconds = 0;
            String label = "Yumurta";
            if (uri != null) {
                String s = uri.getQueryParameter("s");
                String m = uri.getQueryParameter("m");
                if (s != null) seconds = Integer.parseInt(s);
                if (m != null && m.length() > 0 && m.length() <= 40) label = m;
            }
            // Sadece makul yumurta süreleri: 30 sn ile 30 dk arası.
            if (seconds >= 30 && seconds <= 1800) {
                Intent timer = new Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, label)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(timer);
                String time = (seconds / 60) + ":" + String.format("%02d", seconds % 60);
                Toast.makeText(getApplicationContext(), label + " · " + time + " başladı", Toast.LENGTH_SHORT).show();
            }
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(getApplicationContext(), "Saat uygulaması zamanlayıcıyı kabul etmedi", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(getApplicationContext(), "Zamanlayıcı başlatılamadı", Toast.LENGTH_LONG).show();
        }
        finish();
        overridePendingTransition(0, 0);
    }
}
`;

function withTimerActivityManifest(config) {
  return withAndroidManifest(config, (cfg) => {
    const app = AndroidConfig.Manifest.getMainApplicationOrThrow(cfg.modResults);
    app.activity = app.activity ?? [];
    if (app.activity.some((a) => a.$['android:name'] === ACTIVITY_NAME)) return cfg;
    app.activity.push({
      $: {
        'android:name': ACTIVITY_NAME,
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
    return cfg;
  });
}

function withTimerActivitySource(config) {
  return withDangerousMod(config, [
    'android',
    async (cfg) => {
      const pkg = cfg.android?.package;
      if (!pkg) throw new Error('withClockTimer: android.package missing');
      const dir = path.join(cfg.modRequest.platformProjectRoot, 'app/src/main/java', ...pkg.split('.'));
      fs.mkdirSync(dir, { recursive: true });
      fs.writeFileSync(path.join(dir, 'TimerActivity.java'), javaSource(pkg));
      return cfg;
    },
  ]);
}

module.exports = function withClockTimer(config) {
  return withTimerActivitySource(withTimerActivityManifest(config));
};
