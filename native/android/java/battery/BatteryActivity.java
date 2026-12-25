package com.ozkan.widgets.battery;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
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

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Widget'a dokununca açılır: 24 saatlik eğri, iki düzeltme düğmesi, bugünün dökümü, hangi verinin geldiği. */
public class BatteryActivity extends Activity {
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
        BatteryHealth.sync(this, () -> {
            busy = false;
            if (!isDestroyed()) draw();
        });
    }

    /** İzinler diğer widget'larla ortak: açıksa hiçbir şey sorulmaz. Önce beden verileri, sonra arka planda okuma. */
    private void ask() {
        if (!BatteryHealth.supported()) return;
        asked = true;
        List<String> missing = BatteryHealth.missing(this);
        if (!missing.isEmpty()) requestPermissions(missing.toArray(new String[0]), 1);
        else if (!BatteryHealth.has(this, BatteryHealth.BACKGROUND)) requestPermissions(new String[] {BatteryHealth.BACKGROUND}, 2);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        long took = SystemClock.elapsedRealtime() - askedAt;
        askedAt = 0;
        boolean granted = code == 1 ? BatteryHealth.missing(this).isEmpty() : BatteryHealth.has(this, BatteryHealth.BACKGROUND);
        if (code == 1 && BatteryHealth.has(this, BatteryHealth.SLEEP) && !BatteryHealth.has(this, BatteryHealth.BACKGROUND)) requestPermissions(new String[] {BatteryHealth.BACKGROUND}, 2);
        // İki kez reddedilen izni sistem pencere açmadan geri çevirir: o zaman ayar sayfası açılır.
        else if (!granted && took < 700) manage();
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

    // ---------- çizim ----------

    private void draw() {
        long now = System.currentTimeMillis();
        BatteryModel.Forecast f = BatteryStore.forecast(this);
        page.removeAllViews();
        boolean sleep = BatteryHealth.has(this, BatteryHealth.SLEEP);
        add(text("Pil", 17, R.color.sleep_soft, false), 0);
        add(text(f.ready ? String.valueOf(Math.round(f.now)) : sleep ? "Veri yok" : "İzin gerekli", 52, R.color.sleep_ink, true), 4);
        String note = !BatteryHealth.supported() ? "Bu widget Android 14 ve üstünde çalışır."
            : !sleep ? "Pil uykuyla dolar, nabız ve hareketle boşalır. Health Connect'te uyku, nabız, dinlenik nabız, HRV ve adım okumaya izin ver."
            : !f.ready ? "Health Connect'te Fitbit'ten gelen uyku kaydı yok. Google Health'in Health Connect'e yazdığından emin ol."
            : BatteryWidgetProvider.trend(f).substring(2, 3).toUpperCase(Locale.forLanguageTag("tr")) + BatteryWidgetProvider.trend(f).substring(3) + ". " + BatteryWidgetProvider.why(f, now) + ".";
        add(text(note, 17, R.color.sleep_soft, false), 8);

        if (BatteryHealth.supported() && !BatteryHealth.missing(this).isEmpty()) {
            if (sleep) add(text("Bazı sağlık izinleri kapalı. Onlarsız da çalışır, daha kaba tahmin eder.", 15, R.color.energy_peak, false), 20);
            add(button("İzinleri aç", v -> again()), 16);
        } else if (BatteryHealth.supported() && !BatteryHealth.has(this, BatteryHealth.BACKGROUND)) {
            add(text("Arka plan izni kapalı: widget sadece buraya girince yenilenir.", 15, R.color.energy_peak, false), 20);
            add(button("Arka plan iznini aç", v -> again()), 12);
        }

        if (f.ready) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(200));
            p.topMargin = dp(24);
            page.addView(new Chart(this, f), p);
            legend();

            LinearLayout row = new LinearLayout(this);
            for (int way : new int[] {1, -1}) {
                TextView b = button(way > 0 ? "Daha doluyum" : "Daha boşum", v -> {
                    BatteryWidgetProvider.fix(this, way);
                    draw();
                });
                LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(0, -2, 1);
                if (way < 0) q.setMarginStart(dp(8));
                row.addView(b, q);
            }
            add(row, 28);
            add(text("Pil hissettiğinle uyuşmuyorsa bas: o anı kaydırır ve sana göre dolma ya da boşalma hızını biraz değiştirir. Yanlış bastıysan 15 dakika içinde ötekine bas, geri alır. Hiç basmasan da çalışır.", 13, R.color.sleep_soft, false), 8);

            add(text("Bugün", 17, R.color.sleep_ink, true), 28);
            for (String[] x : BatteryWidgetProvider.facts(f)) row(x[0], x[1]);
        }
        if (sleep) data(f, now);
        add(text("Kaba bir tahmin, tıbbi ölçüm değil. Verin sadece bu telefonda durur, hiçbir yere gönderilmez.", 13, R.color.sleep_soft, false), 24);
    }

    /** Hangi veri geliyor, hangisi gelmiyor: pil saçmalarsa ilk bakılacak yer. */
    private void data(BatteryModel.Forecast f, long now) {
        add(text("Gelen veri", 17, R.color.sleep_ink, true), 28);
        long today = BatteryWidgetProvider.local(now).toLocalDate().toEpochDay();
        BatteryModel.Inputs in = BatteryStore.inputs(this, now);
        int nights = 0;
        for (BatteryModel.Sleep s : in.sleeps) if (s.main()) nights++;
        row("Uyku, Fitbit", nights == 0 ? "yok" : (f.fresh ? "dün gece var, " : "dün gece yok, ") + nights + " gece");
        long[] seen = new long[2];
        for (Map.Entry<Long, BatteryModel.Slot> e : in.slots.entrySet()) if (e.getValue().bpm > 0) seen[e.getValue().source] = (e.getKey() + 1) * BatteryModel.SLOT;
        row("Son nabız, Huawei", when(seen[BatteryModel.WATCH], now));
        if (seen[BatteryModel.BAND] > 0) row("Fitbit'le doldurulan, son", when(seen[BatteryModel.BAND], now));
        row("Gece HRV, Huawei", nightly(in.hrv.get(BatteryModel.WATCH), today));
        row("Dinlenik nabız, Huawei", nightly(in.rhr.get(BatteryModel.WATCH), today));
        long day = 0;
        for (long s : in.dayHrv.keySet()) if (now - s * BatteryModel.SLOT < BatteryModel.DAY) day++;
        row("Gündüz HRV, Huawei", in.dayHrv.isEmpty() ? "gelmiyor" : "son 24 saatte " + day + " ölçüm");
        if (!in.dayHrv.isEmpty() && f.dayHrvDays < 14) add(text("Gündüz HRV'si " + f.dayHrvDays + "/14 gün birikti. O zamana kadar pile az karışır.", 13, R.color.sleep_soft, false), 8);
        String error = BatteryStore.prefs(this).getString("error", "");
        if (!error.isEmpty()) add(text("Okuma hatası, " + error, 13, R.color.energy_dip, false), 12);
        add(button("Yenile", v -> sync()), 16);
    }

    private static String when(long at, long now) {
        return at == 0 ? "yok" : now - at < 20 * BatteryModel.HOUR ? BatteryWidgetProvider.clock(Math.min(at, now)) : (now - at) / BatteryModel.HOUR + " saat önce";
    }

    private static String nightly(TreeMap<Long, Double> all, long today) {
        return all.isEmpty() ? "yok" : (all.containsKey(today) ? "dün gece var, " : "dün gece yok, ") + all.size() + " gün";
    }

    private void legend() {
        int[][] items = {{R.color.energy_now, 0}, {R.color.energy_peak, 1}, {R.color.energy_dip, 2}, {R.color.energy_past, 3}};
        String[] names = {"Uyku", "Spor", "Otururken yüksek nabız", "Nabız yok"};
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        for (int[] i : items) {
            View dot = new View(this);
            dot.setBackground(round(i[0], 4));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(8), dp(8));
            if (i[1] > 0) p.setMarginStart(dp(12));
            row.addView(dot, p);
            TextView t = text(names[i[1]], 12, R.color.sleep_soft, false);
            t.setPadding(dp(5), 0, 0, 0);
            row.addView(t);
        }
        add(row, 12);
    }

    private void again() {
        askedAt = SystemClock.elapsedRealtime();
        ask();
    }

    private void row(String name, String value) {
        LinearLayout row = new LinearLayout(this);
        row.addView(text(name, 15, R.color.sleep_soft, false), new LinearLayout.LayoutParams(0, -2, 1));
        TextView v = text(value, 15, R.color.sleep_ink, true);
        v.setPadding(dp(12), 0, 0, 0);
        row.addView(v);
        add(row, 12);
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
        v.setBackground(round(R.color.sleep_box, 26));
        v.setOnClickListener(onClick);
        return v;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(getColor(color));
        d.setCornerRadius(dp(radius));
        return d;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    /** Son 24 saat, 15 dakikalık çubuklar. Renk: o sırada ne vardı. */
    private static final class Chart extends View {
        private final BatteryModel.Forecast f;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Chart(Context c, BatteryModel.Forecast f) {
            super(c);
            this.f = f;
            setContentDescription("Son 24 saatin pil eğrisi, şu an " + Math.round(f.now));
        }

        private int color(int id) {
            return getContext().getColor(id);
        }

        @Override
        protected void onDraw(Canvas g) {
            float d = getResources().getDisplayMetrics().density, left = 28 * d, top = 8 * d, bottom = getHeight() - 22 * d;
            int n = BatteryModel.BARS * BatteryModel.PER_BAR;
            float step = (getWidth() - left) / n;
            paint.setTextSize(12 * d);
            for (int level = 0; level <= 100; level += 50) {
                float y = bottom - (bottom - top) * level / 100;
                paint.setColor(color(R.color.sleep_box));
                g.drawRect(left, y - d / 2, getWidth(), y + d / 2, paint);
                paint.setColor(color(R.color.sleep_soft));
                paint.setTextAlign(Paint.Align.LEFT);
                g.drawText(String.valueOf(level), 0, y + 4 * d, paint);
            }
            for (int i = 0; i < f.curve.length; i++) {
                int k = f.curveKinds[i];
                paint.setColor(color(k == BatteryModel.SLEEP ? R.color.energy_now : k == BatteryModel.SPORT ? R.color.energy_peak : k == BatteryModel.TENSE ? R.color.energy_dip
                    : k == BatteryModel.GUESS ? R.color.energy_past : R.color.energy_next));
                g.drawRect(left + i * step, bottom - (bottom - top) * (float) f.curve[i] / 100, left + (i + 1) * step - 0.6f * d, bottom, paint);
            }
            paint.setColor(color(R.color.sleep_soft));
            for (int i = 0; i < BatteryModel.BARS; i += 4) {
                g.drawText(String.format(Locale.ROOT, "%02d", BatteryWidgetProvider.local(f.barStart + i * BatteryModel.HOUR).getHour()), left + i * BatteryModel.PER_BAR * step, getHeight() - 4 * d, paint);
            }
        }
    }
}
