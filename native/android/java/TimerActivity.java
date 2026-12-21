package com.ozkan.widgets;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.AlarmClock;
import android.widget.Toast;

import com.ozkan.widgets.egg.EggBridge;

/**
 * Görünmez aracı ekran: widget'lardan gelen istekleri Saat uygulamasına iletir ve hemen kapanır.
 *  ozkanwidgets://timer?s=405&m=Etiket      -> Saat'te zamanlayıcı başlat (JS widget'lar için)
 *  ozkanwidgets://egg?start=kayisi&mode=hot -> yumurta widget'ı: zamanlayıcı + geri sayım
 *  ozkanwidgets://egg?stop=1                -> yumurta widget'ı: durdur, Saat'in zamanlayıcı ekranını aç
 * exported=false: başka app'ler bu ekranı çağıramaz.
 */
public class TimerActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            Uri uri = getIntent() != null ? getIntent().getData() : null;
            String host = uri != null ? uri.getHost() : null;
            if ("timer".equals(host)) {
                int seconds = parse(uri.getQueryParameter("s"));
                String m = uri.getQueryParameter("m");
                String label = (m != null && m.length() > 0 && m.length() <= 40) ? m : "Zamanlayıcı";
                startClockTimer(seconds, label);
            } else if ("egg".equals(host)) {
                if (uri.getQueryParameter("stop") != null) {
                    EggBridge.stop(this);
                    try {
                        startActivity(new Intent(AlarmClock.ACTION_SHOW_TIMERS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        toast("Saat'te zamanlayıcıyı da kapat");
                    } catch (Exception e) {
                        toast("Durduruldu. Saat'teki zamanlayıcıyı kapatmayı unutma");
                    }
                } else {
                    EggBridge.Start s = EggBridge.start(this, uri.getQueryParameter("mode"), uri.getQueryParameter("start"));
                    if (s != null) startClockTimer(s.seconds, s.label);
                }
            }
        } catch (Exception e) {
            toast("Zamanlayıcı başlatılamadı");
        }
        finish();
        overridePendingTransition(0, 0);
    }

    private static int parse(String s) {
        try {
            return s == null ? 0 : Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void startClockTimer(int seconds, String label) {
        // Sadece makul süreler: 30 sn ile 30 dk arası.
        if (seconds < 30 || seconds > 1800) return;
        Intent timer = new Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            .putExtra(AlarmClock.EXTRA_MESSAGE, label)
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(timer);
            toast(label + " · " + (seconds / 60) + ":" + String.format(java.util.Locale.ROOT, "%02d", seconds % 60) + " başladı");
        } catch (Exception e) {
            toast("Saat uygulaması zamanlayıcıyı kabul etmedi");
        }
    }

    private void toast(String text) {
        Toast.makeText(getApplicationContext(), text, Toast.LENGTH_SHORT).show();
    }
}
