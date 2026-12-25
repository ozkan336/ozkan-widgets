package com.ozkan.widgets.why;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

/**
 * Görünmez aracı ekran, iki işi var: "Yorgunum"a basılınca ışığı bir kez ölçer (arka plandaki app ölçemez) ve
 * "Claude'a sor" mesajını Claude'da açar. Mesajı göndermez; göndermek Özkan'a kalır.
 */
public class WhyTap extends Activity implements SensorEventListener {
    static final String TIRED = "com.ozkan.widgets.why.TIRED", CLAUDE = "com.ozkan.widgets.why.CLAUDE";
    /** Sensör bu sürede cevap vermezse ışıksız devam. */
    private static final long WAIT = 400;

    private final Handler main = new Handler(Looper.getMainLooper());
    private SensorManager sensors;
    private boolean done;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (CLAUDE.equals(getIntent().getAction())) {
            ask(this);
            leave();
            return;
        }
        sensors = getSystemService(SensorManager.class);
        Sensor light = sensors == null ? null : sensors.getDefaultSensor(Sensor.TYPE_LIGHT);
        if (light == null || !sensors.registerListener(this, light, SensorManager.SENSOR_DELAY_FASTEST)) {
            go(-1);
            return;
        }
        main.postDelayed(() -> go(-1), WAIT);
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        go(e.values[0]);
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    private void go(double lux) {
        if (done) return;
        done = true;
        main.removeCallbacksAndMessages(null);
        if (sensors != null) sensors.unregisterListener(this);
        WhyWidgetProvider.tap(this, getIntent().getStringExtra("token"), WhyModel.LEFT, lux);
        // Kartlar beklemeden çıkar; sonraki kartlar taze veriyle seçilir.
        WhyHealth.sync(this, false, () -> {});
        leave();
    }

    private void leave() {
        finish();
        overridePendingTransition(0, 0);
    }

    @Override
    protected void onDestroy() {
        if (sensors != null) sensors.unregisterListener(this);
        main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    /** Bu bağlantı Claude app'i kuruluysa orada, değilse tarayıcıda açılır; yazı hazır gelir. */
    static void ask(Context c) {
        Uri to = new Uri.Builder().scheme("https").authority("claude.ai").path("new").appendQueryParameter("q", WhyFlow.prompt(c, System.currentTimeMillis())).build();
        try {
            c.startActivity(new Intent(Intent.ACTION_VIEW, to).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(c, "Claude açılamadı. Widget'a dokunup mesajı kopyala.", Toast.LENGTH_LONG).show();
        }
    }
}
