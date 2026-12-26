package com.ozkan.widgets.wave;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.ozkan.widgets.R;

import java.util.TimeZone;

/** Widget'a dokununca açılır: günün dalgası, altı dilimin saatleri, dün gece. */
public class WaveActivity extends Activity {
    private static final String SLEEP = "android.permission.health.READ_SLEEP", BACKGROUND = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND";
    /** WaveText.NAME sırasıyla. */
    private static final String[] TIP = {"Beynin daha açılmadı. Işık ve hareket hızlandırır.", "Zor, kafa isteyen işi buraya koy.", "Kolay iş ya da kısa şekerleme.",
        "Yaratıcı iş ya da spor için ikinci şans.", "Işığı ve ekranı kıs.", "En kolay uyuyacağın saat."};

    private LinearLayout page;
    private boolean asked, busy;
    private long askedAt;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        asked = state != null && state.getBoolean("asked");
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(24), dp(24), dp(24), dp(24));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(getColor(R.color.sleep_ground));
        scroll.addView(page);
        if (Build.VERSION.SDK_INT >= 30) {
            scroll.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                page.setPadding(dp(24) + bars.left, dp(24) + bars.top, dp(24) + bars.right, dp(24) + bars.bottom);
                return insets;
            });
        }
        setContentView(scroll);
        if (!asked) ask();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("asked", asked);
    }

    @Override
    protected void onResume() {
        super.onResume();
        draw();
        sync();
    }

    private void sync() {
        if (busy) return;
        busy = true;
        WaveHealth.sync(this, true, () -> {
            busy = false;
            WaveWidgetProvider.updateAll(this);
            if (!isDestroyed()) draw();
        });
    }

    /** İzinler öteki widget'larla ortak: açıksa hiçbir şey sorulmaz. */
    private void ask() {
        if (Build.VERSION.SDK_INT < 34) return;
        asked = true;
        if (!has(SLEEP) || !has(WaveHealth.STEPS)) requestPermissions(has(SLEEP) ? new String[] {WaveHealth.STEPS} : new String[] {SLEEP, WaveHealth.STEPS}, 1);
        else if (!has(BACKGROUND)) requestPermissions(new String[] {BACKGROUND}, 2);
    }

    private boolean has(String permission) {
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        long took = SystemClock.elapsedRealtime() - askedAt;
        askedAt = 0;
        if (code == 1 && has(SLEEP) && !has(BACKGROUND)) requestPermissions(new String[] {BACKGROUND}, 2);
        // İki kez reddedilen izni sistem pencere açmadan geri çevirir: o zaman ayar sayfası açılır.
        else if ((code == 1 ? !has(SLEEP) || !has(WaveHealth.STEPS) : !has(BACKGROUND)) && took < 700) manage();
        draw();
        sync();
    }

    private void manage() {
        for (Intent i : new Intent[] {new Intent("android.health.connect.action.MANAGE_HEALTH_PERMISSIONS").putExtra(Intent.EXTRA_PACKAGE_NAME, getPackageName()),
            new Intent("android.health.connect.action.HEALTH_HOME_SETTINGS")}) {
            try {
                startActivity(i);
                return;
            } catch (RuntimeException ignored) {
                // bu telefonda açılamıyor: sıradakini dene
            }
        }
    }

    private void draw() {
        long now = System.currentTimeMillis();
        WaveModel.Wave w = WaveWidgetProvider.wave(this, now);
        page.removeAllViews();
        boolean old = Build.VERSION.SDK_INT < 34, allowed = !old && has(SLEEP);
        if (!w.ready) {
            add(text("Gün dalgası", 17, R.color.sleep_soft, false), 0);
            add(text(allowed ? "Veri yok" : "İzin gerekli", 40, R.color.sleep_ink, true), 4);
            add(text(old ? "Bu widget Android 14 ve üstünde çalışır." : allowed ? "Health Connect'te Fitbit'ten gelen uyku kaydı yok. Google Health'in Health Connect'e yazdığından emin ol."
                : "Dalga uykundan ve adımlarından çıkar. Health Connect'te ikisini okumaya izin ver.", 17, R.color.sleep_soft, false), 8);
        } else {
            add(text(WaveText.line(w, now), 17, R.color.sleep_soft, false), 0);
            add(text(WaveText.hero(w, now), 36, R.color.sleep_ink, true), 4);
        }
        if (!old && !allowed) add(button("Uyku iznini aç", v -> again()), 20);
        else if (!old && !has(WaveHealth.STEPS)) {
            add(text("Adım izni kapalı: vücut saatin sadece kalkışından tahmin ediliyor.", 15, R.color.sleep_accent, false), 20);
            add(button("Adım iznini aç", v -> again()), 12);
        }
        else if (!old && !has(BACKGROUND)) {
            add(text("Arka plan izni kapalı: yeni gece sadece buraya girince okunur.", 15, R.color.sleep_accent, false), 20);
            add(button("Arka plan iznini aç", v -> again()), 12);
        }
        if (!w.ready) return;

        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(230));
        p.topMargin = dp(20);
        page.addView(new Chart(this, w, now), p);

        int phase = w.phase(now);
        for (int i = 0; i < WaveText.NAME.length; i++) {
            boolean on = WaveText.PHASE[i] == phase;
            int color = on ? R.color.sleep_accent : R.color.sleep_ink;
            row(WaveText.NAME[i], WaveText.span(w, WaveText.PHASE[i]), color, i == 0 ? 24 : 16);
            if (w.has(WaveText.PHASE[i])) add(text(TIP[i], 14, R.color.sleep_soft, false), 2);
        }

        String slept = w.asleep / 60 + " sa " + w.asleep % 60 + " dk";
        add(text(w.fresh ? "Kalkış " + WaveText.clock(w.wake) + ", uyku " + slept + " (Fitbit). Az uyursan dalga alçalır, uyku saatin günlerce kayarsa dalga da kayar."
            : "Dün gece Fitbit'ten gelmedi. Dalga her zamanki kalkışına göre çizildi, " + WaveText.clock(w.wake) + ".", 15, R.color.sleep_soft, false), 28);
        WaveClock.Rhythm r = WaveHealth.rhythm(this, now, TimeZone.getDefault().getOffset(now));
        String source = WaveHealth.prefs(this).getString("source", "");
        add(text(w.clocked ? "Vücut saatin " + r.days + " günlük adımından hesaplandı" + (source.contains("fitbit") ? " (Fitbit)" : "") + ". Son adım verisi " + (now - r.last > 20 * WaveModel.HOUR ? "bugün gelmedi." : WaveText.clock(Math.min(now, r.last)) + ".")
            : "Vücut saatin şimdilik sadece kalkışından tahmin ediliyor: adımı olan " + r.days + " gün var, 5 gerekiyor.", 15, R.color.sleep_soft, false), 12);
        add(text("Rise'ın da temel aldığı SAFTE modeliyle çizildi. Tahmindir, ölçüm değil. Saatler bir saat kadar oynayabilir.", 13, R.color.sleep_soft, false), 12);
    }

    private void again() {
        askedAt = SystemClock.elapsedRealtime();
        ask();
    }

    private void row(String name, String value, int color, int top) {
        LinearLayout row = new LinearLayout(this);
        row.addView(text(name, 17, color, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextView v = text(value, 17, color, false);
        v.setPadding(dp(12), 0, 0, 0);
        row.addView(v);
        add(row, top);
    }

    private void add(View v, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(top);
        page.addView(v, p);
    }

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(sp);
        v.setTextColor(getColor(color));
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    private TextView button(String label, View.OnClickListener onClick) {
        TextView v = text(label, 17, R.color.sleep_ink, true);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(52));
        GradientDrawable d = new GradientDrawable();
        d.setColor(getColor(R.color.sleep_box));
        d.setCornerRadius(dp(26));
        v.setBackground(d);
        v.setOnClickListener(onClick);
        return v;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private static final class Chart extends View {
        private final WaveModel.Wave w;
        private final long now;

        Chart(Context c, WaveModel.Wave w, long now) {
            super(c);
            this.w = w;
            this.now = now;
            setContentDescription(WaveText.spoken(w));
        }

        @Override
        protected void onDraw(Canvas g) {
            WaveDraw.draw(getContext(), g, getWidth(), getHeight(), getResources().getDisplayMetrics().density, w, now, 13);
        }
    }
}
