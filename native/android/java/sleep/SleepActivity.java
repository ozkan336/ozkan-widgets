package com.ozkan.widgets.sleep;

import android.app.Activity;
import android.content.Intent;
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

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Widget'a dokununca açılır: izinleri ister, uykuyu hemen okur, uyku ihtiyacını ayarlatır, 14 geceyi listeler.
 * Health Connect'in "bu app veriyi ne yapıyor" bağlantısı da buraya gelir.
 */
public class SleepActivity extends Activity {
    private LinearLayout page;
    private boolean asked;
    private long askedAt; // düğmeyle istendiyse ne zaman
    /** Widget'taki yenile simgesinden gelindiğini söyler. */
    static final String FITBIT = "fitbit";
    private final SyncRow row = new SyncRow(this, new SyncRow.Page() {
        @Override
        public boolean waiting() {
            return SleepStore.read(SleepActivity.this).waiting();
        }

        @Override
        public void read(Runnable then) {
            SleepHealth.sync(SleepActivity.this, (ok, changed) -> then.run());
        }

        @Override
        public void opened() {
            SleepSyncJob.soon(SleepActivity.this);
        }

        @Override
        public void draw() {
            SleepActivity.this.draw();
        }
    });

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        asked = state != null && state.getBoolean("asked");
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(getColor(R.color.sleep_ground));
        scroll.addView(page);
        page.setPadding(dp(24), dp(24), dp(24), dp(24));
        if (Build.VERSION.SDK_INT >= 30) {
            scroll.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                page.setPadding(dp(24) + bars.left, dp(24) + bars.top, dp(24) + bars.right, dp(24) + bars.bottom);
                return insets;
            });
        }
        setContentView(scroll);
        boolean about = getIntent() != null && "android.intent.action.VIEW_PERMISSION_USAGE".equals(getIntent().getAction());
        if (!about && !asked) ask();
        if (state == null && getIntent() != null && getIntent().getBooleanExtra(FITBIT, false)) row.openIfMissing();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent.getBooleanExtra(FITBIT, false)) row.openIfMissing();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("asked", asked);
    }

    @Override
    protected void onResume() {
        super.onResume();
        row.resume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        row.pause();
    }

    /** Önce uyku, o verilince arka planda okuma: Health Connect ikinciyi birincisiz vermez. */
    private void ask() {
        if (!SleepHealth.supported()) return;
        asked = true;
        if (!SleepHealth.canRead(this)) requestPermissions(new String[] {SleepHealth.READ_SLEEP}, 1);
        else if (!SleepHealth.canReadInBackground(this)) requestPermissions(new String[] {SleepHealth.READ_BACKGROUND}, 2);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        boolean granted = code == 1 ? SleepHealth.canRead(this) : SleepHealth.canReadInBackground(this);
        long took = SystemClock.elapsedRealtime() - askedAt;
        askedAt = 0;
        if (granted && code == 1 && !SleepHealth.canReadInBackground(this)) ask();
        // İki kez reddedilen izni sistem pencere açmadan geri çevirir: o zaman ayar sayfası açılır.
        else if (!granted && took < 700) manage();
    }

    private void askAgain() {
        askedAt = SystemClock.elapsedRealtime();
        ask();
    }

    private void manage() {
        try {
            startActivity(new Intent("android.health.connect.action.MANAGE_HEALTH_PERMISSIONS").putExtra(Intent.EXTRA_PACKAGE_NAME, getPackageName()));
        } catch (RuntimeException e) {
            try {
                startActivity(new Intent("android.health.connect.action.HEALTH_HOME_SETTINGS"));
            } catch (RuntimeException ignored) {
                // Health Connect ayarı bu telefonda açılamıyor
            }
        }
    }

    private void home() {
        try {
            startActivity(new Intent("android.health.connect.action.HEALTH_HOME_SETTINGS"));
        } catch (RuntimeException e) {
            manage();
        }
    }

    // ---------- çizim ----------

    private void draw() {
        SleepStore.Summary s = SleepStore.read(this);
        page.removeAllViews();
        boolean read = SleepHealth.canRead(this), background = SleepHealth.canReadInBackground(this), ok = s.status == SleepStore.OK;
        add(text("Uyku borcu", 17, R.color.sleep_soft, false), 0);
        TextView hero = text("", 52, R.color.sleep_ink, true);
        hero.setText(ok ? SleepWidgetProvider.units(SleepStore.span(s.debt)) : !read ? "İzin gerekli" : s.status == SleepStore.READ_ERROR ? "Okunamadı" : "Veri yok");
        add(hero, 4);
        String note = !SleepHealth.supported() ? "Bu widget Android 14 ve üstünde çalışır."
            : !read ? "Widget'ın Health Connect'teki uyku kaydını okumasına izin ver."
            : s.status == SleepStore.READ_ERROR ? "Health Connect okumaya hata verdi (" + SleepStore.readError(this) + "). İzinlerin tamam, sorun Google Health'te değil."
            : !ok && SleepStore.readRecords(this) > 0 ? "Health Connect'te uyku kaydı var ama hepsi 2 saatten kısa ya da 2 haftadan eski."
            : !ok ? "Health Connect'te son 2 haftadan hiç uyku kaydı yok. Google Health'te Bağlantılar → Partner apps → Health Connect'e gir, uyku yazma iznini aç ve oradaki senkron düğmesine bas."
            : s.debt == 0 && s.fresh ? "Borcun yok: " + s.count + " gecenin ortalaması " + SleepStore.span(s.average) + "." + (s.bed >= 0 ? " Bu gece " + SleepStore.clock(s.bed) + " gibi yatman yeter." : "")
            : !s.fresh ? (s.waiting() ? "Dün gece henüz yok, borç önceki gecelerden hesaplandı." : "Bu gecenin uykusu sabah eklenir.")
            : s.bed >= 0 ? "Bu gece " + SleepStore.clock(s.bed) + " gibi yatarsan borç " + (s.debtAfter == 0 ? "biter." : SleepStore.span(s.debtAfter) + " olur.") : "";
        if (!note.isEmpty()) add(text(note, 17, R.color.sleep_soft, false), 8);

        if (SleepHealth.supported() && !read) {
            add(button("Uyku iznini aç", true, v -> askAgain()), 20);
        } else if (read && !background) {
            add(text("Arka plan izni kapalı: widget sadece buraya girince yenilenir.", 15, R.color.sleep_accent, false), 20);
            add(button("Arka plan iznini aç", true, v -> askAgain()), 12);
        }

        if (ok) add(row.view(), 20);
        if (read && !ok) {
            add(button("Health Connect'i aç", true, v -> home()), 20);
            add(button("Tekrar oku", false, v -> row.sync()), 12);
        }

        // Uyku ihtiyacı
        LinearLayout card = new LinearLayout(this);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(12), dp(12), dp(12));
        card.setBackground(round(R.color.sleep_box, 20));
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(text("Uyku ihtiyacın", 15, R.color.sleep_soft, false));
        words.addView(text(SleepStore.span(s.need), 22, R.color.sleep_ink, true));
        card.addView(words, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(step("−", "15 dakika azalt", -SleepStore.NEED_STEP, s.need), new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout.LayoutParams plus = new LinearLayout.LayoutParams(dp(48), dp(48));
        plus.setMarginStart(dp(8));
        card.addView(step("+", "15 dakika artır", SleepStore.NEED_STEP, s.need), plus);
        add(card, 24);

        if (ok) {
            add(text("Son 14 gece", 17, R.color.sleep_ink, true), 28);
            DateTimeFormatter day = DateTimeFormatter.ofPattern("d MMMM, EEEE", Locale.forLanguageTag("tr"));
            for (int i = 0; i < SleepStore.NIGHTS; i++) {
                SleepStore.Night n = s.nights[i];
                LinearLayout row = new LinearLayout(this);
                row.addView(text(LocalDate.ofEpochDay(s.anchor - i).format(day), 15, R.color.sleep_soft, false), new LinearLayout.LayoutParams(0, -2, 1));
                row.addView(text(n == null ? "veri yok" : SleepStore.span(n.asleep), 15, n == null ? R.color.sleep_soft : n.asleep >= s.need ? R.color.sleep_ink : R.color.sleep_accent, n != null));
                add(row, 12);
            }
            add(text("Sarı geceler ihtiyacının altında. Dün gece hesabın %15'i, geri kalanı önceki 13 gece; yakın geceler daha ağır basar. Verisi olmayan gece sayılmaz.", 13, R.color.sleep_soft, false), 20);
        }
        if (read && SleepStore.readAt(this) > 0) {
            String when = DateTimeFormatter.ofPattern("HH:mm").format(Instant.ofEpochMilli(SleepStore.readAt(this)).atZone(ZoneId.systemDefault()));
            String error = SleepStore.readError(this), sources = SleepStore.readSources(this);
            add(text("Son okuma " + when + ": " + (error.isEmpty() ? SleepStore.readRecords(this) + " kayıt" + (sources.isEmpty() ? "" : " (" + sources + ")") : "hata, " + error), 13, R.color.sleep_soft, false), 20);
        }
        add(text("Uyku, nabız, HRV ve adım verin sadece bu telefonda durur, hiçbir yere gönderilmez.", 13, R.color.sleep_soft, false), 12);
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

    private TextView button(String label, boolean strong, View.OnClickListener onClick) {
        TextView v = text(label, 17, strong ? R.color.sleep_on_accent : R.color.sleep_ink, true);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(52));
        v.setBackground(round(strong ? R.color.sleep_accent : R.color.sleep_box, 26));
        v.setOnClickListener(onClick);
        return v;
    }

    private TextView step(String sign, String says, int by, int need) {
        TextView v = text(sign, 24, R.color.sleep_ink, true);
        boolean can = SleepStore.clampNeed(need + by) != need;
        v.setGravity(Gravity.CENTER);
        v.setContentDescription(says);
        v.setAlpha(can ? 1f : 0.4f);
        v.setEnabled(can);
        v.setBackground(round(R.color.sleep_short, 24));
        v.setOnClickListener(x -> {
            SleepStore.setNeed(this, need + by);
            SleepWidgetProvider.updateAll(this);
            draw();
        });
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
}
