package com.ozkan.widgets.sleep;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.ozkan.widgets.R;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * "Senkronize et" satırı: solda son durum, sağda düğme. Uyku borcu ve gün dalgası ekranları ortak kullanır.
 * Health Connect'e Google Health yazar, biz yazdıramayız: gece gelmediyse düğme onu açar, dönünce
 * ekran açık kaldıkça 5 saniyede bir, en çok 3 dakika yeniden bakılır.
 */
public final class SyncRow {
    /** Satırın durduğu ekran. */
    public interface Page {
        /** Sabah oldu, gecenin kaydı yok. */
        boolean waiting();

        /** Ekranın bütün verisini okur, bitince then'i ana iş parçacığında bir kez çağırır. */
        void read(Runnable then);

        /** Google Health açıldı: ekrana dönülmese de birazdan bakacak işi kur. */
        void opened();

        void draw();
    }

    private static final int AGAIN = 5000, TRIES = 36;

    private final Activity activity;
    private final Page page;
    private final Handler clock = new Handler(Looper.getMainLooper());
    private final Runnable look = this::look;
    private int tries;
    private boolean busy, noApp, openIfMissing;

    public SyncRow(Activity activity, Page page) {
        this.activity = activity;
        this.page = page;
    }

    public void resume() {
        tries = TRIES;
        page.draw();
        sync();
    }

    public void pause() {
        clock.removeCallbacks(look);
        tries = 0;
    }

    /** Widget'taki yenile simgesinden gelindi: okuduktan sonra gece hâlâ yoksa Google Health kendiliğinden açılır. */
    public void openIfMissing() {
        openIfMissing = true;
    }

    public void sync() {
        if (busy) return;
        busy = true;
        page.read(() -> {
            busy = false;
            if (activity.isDestroyed()) return;
            page.draw();
            boolean open = openIfMissing && tries > 0;
            if (open) openIfMissing = false;
            if (open && page.waiting() && SleepStore.readError(activity).isEmpty()) open();
            else next();
        });
        if (busy) page.draw();
    }

    private void next() {
        clock.removeCallbacks(look);
        if (tries > 0 && SleepHealth.canRead(activity) && page.waiting()) clock.postDelayed(look, AGAIN);
    }

    /** Sadece uykuya bakar. Yeni kayıt geldiyse ekranın bütün verisi yeniden okunur. */
    private void look() {
        tries--;
        if (busy) return;
        long before = SleepStore.fitbitLast(activity);
        SleepHealth.sync(activity, (ok, changed) -> {
            if (activity.isDestroyed()) return;
            if (changed || SleepStore.fitbitLast(activity) != before) sync();
            else next();
        });
    }

    private void open() {
        try {
            Intent app = activity.getPackageManager().getLaunchIntentForPackage(SleepStore.fitbitApp(activity));
            if (app == null) throw new IllegalStateException("app bulunamadı"); // adı manifest'teki <queries> içinde olmalı
            activity.startActivity(app);
            noApp = false;
            page.opened();
        } catch (RuntimeException e) {
            Log.w("SyncRow", "Google Health açılamadı", e);
            noApp = true;
            page.draw();
            next();
        }
    }

    public View view() {
        boolean waiting = page.waiting();
        long last = SleepStore.fitbitLast(activity);
        String error = SleepStore.readError(activity), state;
        if (noApp && waiting) state = "Google Health açılamadı, elle açıp geri dön.";
        else if (!error.isEmpty()) state = "Health Connect okunamadı (" + error + ").";
        else if (!waiting) state = (newest(last) ? "Dün gece alındı. " : "") + "Son bakış " + DateTimeFormatter.ofPattern("HH:mm").format(at(SleepStore.readAt(activity))) + ".";
        else if (newest(last)) state = "Fitbit'in bugünkü kaydı 2 saatten kısa, gece sayılmadı.";
        else state = "Dün gece Health Connect'e henüz yazılmamış. Düğme Google Health'i açar, dönünce ben alırım.";

        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(text(state, 14, R.color.sleep_soft), new LinearLayout.LayoutParams(0, -2, 1));
        TextView b = text(busy ? "Bakıyor" : "Senkronize et", 15, R.color.sleep_ink);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(52));
        b.setPadding(dp(18), 0, dp(18), 0);
        GradientDrawable d = new GradientDrawable();
        d.setColor(activity.getColor(R.color.sleep_box));
        d.setCornerRadius(dp(26));
        b.setBackground(d);
        b.setOnClickListener(v -> {
            if (busy) return;
            tries = TRIES;
            if (waiting && error.isEmpty()) open();
            else sync();
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.setMarginStart(dp(16));
        row.addView(b, p);
        return row;
    }

    /** Fitbit bugün biten bir uyku yazmış mı. */
    private static boolean newest(long last) {
        return last > 0 && at(last).toLocalDate().equals(LocalDate.now());
    }

    private static java.time.ZonedDateTime at(long ms) {
        return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault());
    }

    private TextView text(String value, int sp, int color) {
        TextView v = new TextView(activity);
        v.setText(value);
        v.setTextSize(sp);
        v.setTextColor(activity.getColor(color));
        return v;
    }

    private int dp(int v) {
        return Math.round(v * activity.getResources().getDisplayMetrics().density);
    }
}
