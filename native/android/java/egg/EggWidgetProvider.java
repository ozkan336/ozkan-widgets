package com.ozkan.widgets.egg;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.SizeF;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import com.ozkan.widgets.R;
import com.ozkan.widgets.TimerActivity;

import java.util.HashMap;
import java.util.Map;

/**
 * Yumurta widget'ı: mod seç (kaynar / soğuk) -> kıvam seç -> Saat'te zamanlayıcı başlar,
 * widget'ta canlı geri sayım akar -> bitince "Hazır". Her boyut için ayrı düzen.
 */
public class EggWidgetProvider extends AppWidgetProvider {
    static final int FLAT = 0, SMALL = 1, WIDE = 2, TALL = 3, LARGE = 4;

    private static final int[] ROW = {R.id.egg_row_0, R.id.egg_row_1, R.id.egg_row_2, R.id.egg_row_3};
    private static final int[] ROW_ART = {R.id.egg_row_art_0, R.id.egg_row_art_1, R.id.egg_row_art_2, R.id.egg_row_art_3};
    private static final int[] ROW_NAME = {R.id.egg_row_name_0, R.id.egg_row_name_1, R.id.egg_row_name_2, R.id.egg_row_name_3};
    private static final int[] ROW_NOTE = {R.id.egg_row_note_0, R.id.egg_row_note_1, R.id.egg_row_note_2, R.id.egg_row_note_3};
    private static final int[] ROW_TIME = {R.id.egg_row_time_0, R.id.egg_row_time_1, R.id.egg_row_time_2, R.id.egg_row_time_3};

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) update(c, m, id);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) {
        update(c, m, id);
    }

    @Override
    public void onReceive(Context c, Intent intent) {
        super.onReceive(c, intent);
        String action = intent.getAction();
        if (action == null) return;
        switch (action) {
            case EggTimer.ACTION_MODE:
                EggTimer.setMode(c, intent.getStringExtra("mode"));
                EggTimer.updateAll(c);
                break;
            case EggTimer.ACTION_HOME:
                EggTimer.home(c);
                EggTimer.updateAll(c);
                break;
            case EggTimer.ACTION_PICK:
                EggTimer.backToPick(c);
                EggTimer.updateAll(c);
                break;
            case EggTimer.ACTION_TICK:
                EggTimer.updateAll(c);
                break;
            default:
                break;
        }
    }

    static void update(Context c, AppWidgetManager m, int id) {
        if (Build.VERSION.SDK_INT >= 31) {
            Map<SizeF, RemoteViews> map = new HashMap<>();
            map.put(new SizeF(180f, 40f), build(c, FLAT));
            map.put(new SizeF(100f, 100f), build(c, SMALL));
            map.put(new SizeF(250f, 100f), build(c, WIDE));
            map.put(new SizeF(100f, 280f), build(c, TALL));
            map.put(new SizeF(250f, 280f), build(c, LARGE));
            m.updateAppWidget(id, new RemoteViews(map));
        } else {
            Bundle o = m.getAppWidgetOptions(id);
            int w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH);
            int h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT);
            int size = h < 100 ? FLAT : (w >= 250 ? (h >= 280 ? LARGE : WIDE) : (h >= 280 ? TALL : SMALL));
            m.updateAppWidget(id, build(c, size));
        }
    }

    static RemoteViews build(Context c, int size) {
        EggTimer.State s = EggTimer.read(c);
        if (s.mode.isEmpty()) return home(c, size);
        if (s.egg < 0) return pick(c, size, s.mode);
        return run(c, size, s);
    }

    // ---------- tıklamalar ----------

    private static PendingIntent broadcast(Context c, int req, String action, String mode) {
        Intent i = new Intent(c, EggWidgetProvider.class).setAction(action);
        if (mode != null) i.putExtra("mode", mode);
        return PendingIntent.getBroadcast(c, req, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent activity(Context c, int req, String uri) {
        Intent i = new Intent(c, TimerActivity.class)
            .setAction(Intent.ACTION_VIEW)
            .setData(Uri.parse(uri))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c, req, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent startEgg(Context c, String mode, int egg) {
        int req = 200 + ("cold".equals(mode) ? 10 : 0) + egg;
        return activity(c, req, "ozkanwidgets://egg?start=" + EggTimer.IDS[egg] + "&mode=" + mode);
    }

    private static int dp(Context c, int value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    private static int vis(boolean show) {
        return show ? View.VISIBLE : View.GONE;
    }

    // ---------- 1) Mod seçimi ----------

    private static RemoteViews home(Context c, int size) {
        boolean small = size == SMALL, flat = size == FLAT;
        RemoteViews v = new RemoteViews(c.getPackageName(), (size == TALL || small) ? R.layout.egg_home_col : R.layout.egg_home_row);
        v.setViewVisibility(R.id.egg_home_title, vis(!flat));
        v.setTextViewTextSize(R.id.egg_home_title, TypedValue.COMPLEX_UNIT_SP, small ? 15 : 26);
        v.setViewVisibility(R.id.egg_tile_hot_glyph, vis(!flat && !small));
        v.setViewVisibility(R.id.egg_tile_cold_glyph, vis(!flat && !small));
        v.setViewVisibility(R.id.egg_tile_hot_note, vis(!small && !flat));
        v.setViewVisibility(R.id.egg_tile_cold_note, vis(!small && !flat));
        if (flat || small) {
            int p12 = dp(c, 12), p6 = dp(c, 6);
            if (flat) v.setViewPadding(android.R.id.background, dp(c, 10), dp(c, 10), dp(c, 10), dp(c, 10));
            v.setViewPadding(R.id.egg_tile_hot, p12, p6, p12, p6);
            v.setViewPadding(R.id.egg_tile_cold, p12, p6, p12, p6);
            v.setInt(R.id.egg_tile_hot_name, "setMaxLines", 1);
            v.setInt(R.id.egg_tile_cold_name, "setMaxLines", 1);
            v.setTextViewTextSize(R.id.egg_tile_hot_name, TypedValue.COMPLEX_UNIT_SP, 15);
            v.setTextViewTextSize(R.id.egg_tile_cold_name, TypedValue.COMPLEX_UNIT_SP, 15);
        }
        v.setOnClickPendingIntent(R.id.egg_tile_hot, broadcast(c, 101, EggTimer.ACTION_MODE, "hot"));
        v.setOnClickPendingIntent(R.id.egg_tile_cold, broadcast(c, 102, EggTimer.ACTION_MODE, "cold"));
        return v;
    }

    // ---------- 2) Kıvam seçimi ----------

    private static RemoteViews pick(Context c, int size, String mode) {
        String pkg = c.getPackageName();
        PendingIntent back = broadcast(c, 103, EggTimer.ACTION_HOME, null);

        if (size == FLAT) {
            RemoteViews v = new RemoteViews(pkg, R.layout.egg_pick_flat);
            v.setOnClickPendingIntent(R.id.egg_back, back);
            for (int i = 0; i < 4; i++) {
                v.setImageViewResource(ROW_ART[i], EggTimer.ART[i]);
                v.setTextViewText(ROW_TIME[i], EggTimer.fmt(EggTimer.seconds(mode, i)));
                v.setOnClickPendingIntent(ROW[i], startEgg(c, mode, i));
                v.setContentDescription(ROW[i], EggTimer.NAMES[i] + ", " + EggTimer.fmt(EggTimer.seconds(mode, i)));
            }
            return v;
        }

        if (size == WIDE || size == SMALL) {
            // 2x2 ızgara. Küçükte yumurta çizimi + süre, genişte isim + süre + kıvam.
            boolean small = size == SMALL;
            RemoteViews v = new RemoteViews(pkg, R.layout.egg_pick_grid);
            v.setTextViewText(R.id.egg_pick_title, small ? ("cold".equals(mode) ? "Soğuk" : "Kaynar") : EggTimer.modeName(mode));
            v.setTextViewTextSize(R.id.egg_pick_title, TypedValue.COMPLEX_UNIT_SP, small ? 15 : 26);
            v.setOnClickPendingIntent(R.id.egg_back, back);
            for (int i = 0; i < 4; i++) {
                String time = EggTimer.fmt(EggTimer.seconds(mode, i));
                v.setImageViewResource(ROW_ART[i], EggTimer.ART[i]);
                v.setTextViewText(ROW_NAME[i], EggTimer.NAMES[i]);
                v.setViewVisibility(ROW_NAME[i], vis(!small));
                v.setTextViewText(ROW_TIME[i], small ? time : time + " · " + EggTimer.NOTES[i]);
                v.setTextColor(ROW_TIME[i], c.getColor(small ? R.color.egg_ink : R.color.egg_soft));
                v.setTextViewTextSize(ROW_TIME[i], TypedValue.COMPLEX_UNIT_SP, small ? 15 : 13);
                v.setOnClickPendingIntent(ROW[i], startEgg(c, mode, i));
                v.setContentDescription(ROW[i], EggTimer.NAMES[i] + ", " + time);
            }
            return v;
        }

        // Uzun ve büyük: isim, kıvam notu ve süreyle liste.
        RemoteViews v = new RemoteViews(pkg, R.layout.egg_pick_list);
        v.setTextViewText(R.id.egg_pick_title, EggTimer.modeName(mode));
        v.setTextViewTextSize(R.id.egg_pick_title, TypedValue.COMPLEX_UNIT_SP, size == LARGE ? 26 : 17);
        v.setOnClickPendingIntent(R.id.egg_back, back);
        for (int i = 0; i < 4; i++) {
            v.setImageViewResource(ROW_ART[i], EggTimer.ART[i]);
            v.setTextViewText(ROW_NAME[i], EggTimer.NAMES[i]);
            v.setTextViewText(ROW_NOTE[i], EggTimer.NOTES[i]);
            v.setTextViewText(ROW_TIME[i], EggTimer.fmt(EggTimer.seconds(mode, i)));
            v.setOnClickPendingIntent(ROW[i], startEgg(c, mode, i));
        }
        return v;
    }

    // ---------- 3) Geri sayım / Hazır ----------

    private static RemoteViews run(Context c, int size, EggTimer.State s) {
        boolean wideish = size == WIDE || size == FLAT;
        RemoteViews v = new RemoteViews(c.getPackageName(), wideish ? R.layout.egg_run_wide : R.layout.egg_run);
        long now = System.currentTimeMillis();
        boolean done = now >= s.end;
        int total = EggTimer.seconds(s.mode, s.egg);

        String name = size == SMALL ? EggTimer.SHORT[s.egg] : EggTimer.NAMES[s.egg];
        if (size == LARGE || size == WIDE) name = EggTimer.NAMES[s.egg] + " · " + EggTimer.modeName(s.mode).toLowerCase(java.util.Locale.forLanguageTag("tr"));
        v.setTextViewText(R.id.egg_run_name, name);

        float big = size == FLAT ? 26 : size == SMALL ? 36 : 48;
        v.setTextViewTextSize(R.id.egg_run_chrono, TypedValue.COMPLEX_UNIT_SP, big);
        v.setTextViewTextSize(R.id.egg_run_done, TypedValue.COMPLEX_UNIT_SP, big);

        if (!done) {
            long base = SystemClock.elapsedRealtime() + (s.end - now);
            v.setChronometer(R.id.egg_run_chrono, base, null, true);
            v.setChronometerCountDown(R.id.egg_run_chrono, true);
            v.setViewVisibility(R.id.egg_run_chrono, View.VISIBLE);
            v.setViewVisibility(R.id.egg_run_done, View.GONE);
            v.setTextViewText(R.id.egg_run_meta, "kaldı · " + EggTimer.fmt(total));
            v.setImageViewResource(R.id.egg_run_action, R.drawable.ic_egg_close);
            v.setInt(R.id.egg_run_action, "setBackgroundResource", R.drawable.egg_bg_circle);
            v.setContentDescription(R.id.egg_run_action, "Durdur");
            v.setOnClickPendingIntent(R.id.egg_run_action, activity(c, 300, "ozkanwidgets://egg?stop=1"));
        } else {
            v.setChronometer(R.id.egg_run_chrono, SystemClock.elapsedRealtime(), null, false);
            v.setViewVisibility(R.id.egg_run_chrono, View.GONE);
            v.setViewVisibility(R.id.egg_run_done, View.VISIBLE);
            v.setTextViewText(R.id.egg_run_meta, "Soğuk suya al");
            v.setImageViewResource(R.id.egg_run_action, R.drawable.ic_egg_again);
            v.setInt(R.id.egg_run_action, "setBackgroundResource", R.drawable.egg_bg_circle_accent);
            v.setContentDescription(R.id.egg_run_action, "Yeni yumurta");
            v.setOnClickPendingIntent(R.id.egg_run_action, broadcast(c, 104, EggTimer.ACTION_HOME, null));
        }
        v.setViewVisibility(R.id.egg_run_meta, vis(size != FLAT));
        boolean art = size != SMALL && size != FLAT;
        v.setImageViewResource(R.id.egg_run_art, EggTimer.ART[s.egg]);
        v.setViewVisibility(R.id.egg_run_art, vis(art));
        // Dikey düzende çizim yoksa boşluk sayıyı alta iter; yatay düzende boşluk hep var.
        v.setViewVisibility(R.id.egg_run_fill, vis(wideish || !art));
        if (size == FLAT) {
            int p10 = dp(c, 10);
            v.setViewPadding(android.R.id.background, dp(c, 14), p10, p10, p10);
        }
        return v;
    }
}
