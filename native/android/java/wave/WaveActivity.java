package com.ozkan.widgets.wave;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.ozkan.widgets.R;
import com.ozkan.widgets.sleep.SleepBridge;

import java.util.TimeZone;

/** Widget'a dokununca açılır: günün dalgası, senkron düğmesi, altı dilimin saatleri, dün gece. */
public class WaveActivity extends Activity {
    private static final String SLEEP = "android.permission.health.READ_SLEEP", BACKGROUND = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND";
    /** WaveText.NAME sırasıyla. */
    private static final String[] TIP = {"Beynin daha açılmadı. Işık ve hareket hızlandırır.", "Zor, kafa isteyen işi buraya koy.", "Kolay iş ya da kısa şekerleme.",
        "Yaratıcı iş ya da spor için ikinci şans.", "Işığı ve ekranı kıs.", "En kolay uyuyacağın saat."};

    private LinearLayout page;
    private boolean asked, busy;
    private long askedAt;
    /** Gece gelmediyse ekran açıkken 5 saniyede bir, en çok 3 dakika yeniden bakılır. */
    private static final int AGAIN = 5000, TRIES = 36;
    private final Handler clock = new Handler(Looper.getMainLooper());
    private final Runnable look = this::look;
    private int tries;
    private boolean noApp;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        asked = state != null && state.getBoolean("asked");
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(24), dp(24), dp(24), dp(24));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xFF000000 | WaveShape.GROUND);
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
        tries = TRIES;
        draw();
        sync();
    }

    @Override
    protected void onPause() {
        super.onPause();
        clock.removeCallbacks(look);
        tries = 0;
    }

    private void sync() {
        if (busy) return;
        busy = true;
        WaveHealth.sync(this, true, () -> {
            busy = false;
            WaveWidgetProvider.updateAll(this);
            if (isDestroyed()) return;
            draw();
            next();
        });
        draw();
    }

    private void next() {
        clock.removeCallbacks(look);
        long now = System.currentTimeMillis();
        if (tries > 0 && has(SLEEP) && WaveWidgetProvider.wave(this, now).waiting(now)) clock.postDelayed(look, AGAIN);
    }

    /** Sadece uykuya bakar. Yeni kayıt geldiyse adımları da okuyup her şeyi yeniler. */
    private void look() {
        tries--;
        if (busy || Build.VERSION.SDK_INT < 34) return;
        long before = SleepBridge.fitbitLast(this);
        SleepBridge.sync(this, () -> {
            if (isDestroyed()) return;
            if (SleepBridge.fitbitLast(this) != before) sync();
            else next();
        });
    }

    /** Health Connect'e yazan Google Health'tir, onu ancak açılınca çalıştırabiliriz. Dönünce onResume yeniden bakar. */
    private void openFitbit() {
        try {
            Intent app = getPackageManager().getLaunchIntentForPackage(SleepBridge.fitbitApp(this));
            if (app == null) throw new IllegalStateException("app bulunamadı"); // adı manifest'teki <queries> içinde olmalı
            startActivity(app);
            noApp = false;
            WaveSyncJob.soon(this);
        } catch (RuntimeException e) {
            Log.w("WaveActivity", "Google Health açılamadı", e);
            noApp = true;
            draw();
        }
    }

    /** Dalganın altındaki satır: solda son durum, sağda düğme. */
    private void syncRow(boolean waiting, long now) {
        long last = SleepBridge.fitbitLast(this), read = SleepBridge.readAt(this);
        String error = SleepBridge.readError(this), state;
        if (noApp) state = "Google Health açılamadı, elle açıp geri dön.";
        else if (!error.isEmpty()) state = "Health Connect okunamadı (" + error + ").";
        else if (!waiting) state = "Dün gece alındı. Son bakış " + WaveText.clock(read) + ".";
        else if (last > 0 && WaveText.day(last) == WaveText.day(now)) state = "Fitbit'in bugünkü kaydı 2 saatten kısa, gece sayılmadı.";
        else state = "Dün gece Health Connect'e henüz yazılmamış. Düğme Google Health'i açar, dönünce ben alırım.";
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(text(state, 14, R.color.sleep_soft, false), new LinearLayout.LayoutParams(0, -2, 1));
        TextView b = button(busy ? "Bakıyor" : "Senkronize et", v -> {
            if (busy) return;
            tries = TRIES;
            if (waiting && error.isEmpty()) openFitbit();
            else sync();
        });
        b.setTextSize(15);
        b.setPadding(dp(18), 0, dp(18), 0);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.leftMargin = dp(16);
        row.addView(b, p);
        add(row, 20);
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
            page.addView(new Top(this, w, now, page.getPaddingLeft(), page.getPaddingTop(), page.getPaddingRight()), new LinearLayout.LayoutParams(-1, dp(330)));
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
        if (allowed) syncRow(!w.ready || w.waiting(now), now);
        if (!w.ready) return;

        int phase = w.phase(now);
        for (int i = 0; i < WaveText.NAME.length; i++) {
            boolean on = WaveText.PHASE[i] == phase;
            int color = on ? 0xFF000000 | new WaveShape(w).color(WaveShape.LINE, now) : getColor(R.color.sleep_ink);
            row(WaveText.NAME[i], WaveText.span(w, WaveText.PHASE[i]), color, i == 0 ? 24 : 16);
            if (w.has(WaveText.PHASE[i])) add(text(TIP[i], 14, R.color.sleep_soft, false), 2);
        }

        String slept = w.asleep / 60 + " sa " + w.asleep % 60 + " dk";
        add(text(w.fresh ? (w.waiting(now) ? "Bu dünün dalgası. Kalkış " : "Kalkış ") + WaveText.clock(w.wake) + ", uyku " + slept + " (Fitbit). Az uyursan dalga alçalır, uyku saatin günlerce kayarsa dalga da kayar."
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
        TextView n = text(name, 17, R.color.sleep_ink, true);
        n.setTextColor(color);
        row.addView(n, new LinearLayout.LayoutParams(0, -2, 1));
        TextView v = text(value, 17, R.color.sleep_ink, false);
        v.setTextColor(color);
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

    /** Widget'ın büyük hali: ışık ekranın köşesinden gelir, dalga iki kenara kadar uzanır. Sayfanın iç boşluğundan dışarı taşar. */
    private static final class Top extends View {
        private final WaveShape s;
        private final String line;
        private final CharSequence hero;
        private final long now;
        private final int left, top, right;
        private Bitmap picture;

        Top(Context c, WaveModel.Wave w, long now, int left, int top, int right) {
            super(c);
            this.now = now;
            this.left = left;
            this.top = top;
            this.right = right;
            s = new WaveShape(w);
            line = WaveText.line(w, now);
            hero = WaveWidgetProvider.units(WaveText.hero(w, now));
            setContentDescription(line + ", " + hero + ". " + WaveText.spoken(w));
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            ((android.view.ViewGroup) getParent()).setClipToPadding(false);
            ((android.view.ViewGroup) getParent()).setClipChildren(false);
        }

        /** Işık ve dalga bir kere resme çizilir: her karede ekran kartına çizdirmek kaydırırken sanal telefonu çökertti. */
        @Override
        protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            if (w <= 0 || h <= 0) return;
            float d = getResources().getDisplayMetrics().density, width = w + left + right, u = d * WaveDraw.unit(width / d);
            picture = Bitmap.createBitmap(Math.round(width), top + h, Bitmap.Config.ARGB_8888);
            Canvas g = new Canvas(picture);
            android.graphics.Path all = new android.graphics.Path();
            all.addRect(0, 0, width, top + h, android.graphics.Path.Direction.CW);
            WaveDraw.glow(g, all, width * 1.15f, u, s, now);
            float high = 190 * d;
            g.translate(0, top + h - high);
            g.clipRect(0, 0, width, high);
            WaveDraw.chart(getContext(), g, width, high, u, 0, s, now);
        }

        @Override
        protected void onDraw(Canvas g) {
            if (picture != null) g.drawBitmap(picture, -left, -top, null);

            TextPaint p = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
            p.setColor(0xFFFFFFFF);
            float sp = getResources().getDisplayMetrics().scaledDensity;
            p.setTextSize(17 * sp);
            p.setTextAlign(Paint.Align.RIGHT);
            g.drawText(line, getWidth(), 22 * sp, p);
            p.setTextAlign(Paint.Align.LEFT);
            p.setTextSize(40 * sp);
            p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            StaticLayout l = StaticLayout.Builder.obtain(hero, 0, hero.length(), p, getWidth()).setAlignment(Layout.Alignment.ALIGN_OPPOSITE).setMaxLines(1).build();
            g.translate(0, 30 * sp);
            l.draw(g);
        }
    }
}
