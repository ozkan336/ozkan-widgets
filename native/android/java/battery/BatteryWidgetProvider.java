package com.ozkan.widgets.battery;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.util.SizeF;
import android.widget.RemoteViews;
import android.widget.Toast;

import com.ozkan.widgets.R;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Pil widget'ı: seviye, yön, son 24 saat, tek satır sebep. Kendiliğinden çalışır. Düzenler: native/gen_battery_layouts.py */
public class BatteryWidgetProvider extends AppWidgetProvider {
    static final String ACTION_FIX = "com.ozkan.widgets.battery.FIX";

    static final int MINI = 0, FLAT = 1, LOW = 2, SMALL = 3, WIDE_LOW = 4, WIDE = 5, TALL = 6, LARGE = 7;
    static final int[] LAYOUT = {R.layout.battery_mini, R.layout.battery_flat, R.layout.battery_low, R.layout.battery_small,
        R.layout.battery_wide_low, R.layout.battery_wide, R.layout.battery_tall, R.layout.battery_large};
    /** Düzenin seçildiği en küçük hücre, dp. */
    static final float[][] FROM = {{40, 40}, {220, 40}, {40, 100}, {100, 155}, {220, 100}, {240, 165}, {120, 300}, {240, 330}};
    /** Nabız bundan eskiyse son kısım tahmindir ve söylenir. Health Sync buluttan okuduğu için bir iki saat gecikme olağan. */
    static final long STALE = 3 * BatteryModel.HOUR;

    private static final int[] BAR = {R.id.battery_bar_0, R.id.battery_bar_1, R.id.battery_bar_2, R.id.battery_bar_3, R.id.battery_bar_4, R.id.battery_bar_5,
        R.id.battery_bar_6, R.id.battery_bar_7, R.id.battery_bar_8, R.id.battery_bar_9, R.id.battery_bar_10, R.id.battery_bar_11,
        R.id.battery_bar_12, R.id.battery_bar_13, R.id.battery_bar_14, R.id.battery_bar_15, R.id.battery_bar_16, R.id.battery_bar_17,
        R.id.battery_bar_18, R.id.battery_bar_19, R.id.battery_bar_20, R.id.battery_bar_21, R.id.battery_bar_22, R.id.battery_bar_23};
    private static final int[] HOUR = {R.id.battery_hour_0, R.id.battery_hour_1, R.id.battery_hour_2, R.id.battery_hour_3, R.id.battery_hour_4, R.id.battery_hour_5};
    private static final int[] FACT_NAME = {R.id.battery_fact_name_0, R.id.battery_fact_name_1, R.id.battery_fact_name_2, R.id.battery_fact_name_3};
    private static final int[] FACT = {R.id.battery_fact_0, R.id.battery_fact_1, R.id.battery_fact_2, R.id.battery_fact_3};

    @Override
    public void onEnabled(Context c) {
        BatterySyncJob.ensure(c);
    }

    @Override
    public void onDisabled(Context c) {
        BatterySyncJob.cancel(c);
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        BatterySyncJob.ensure(c);
        updateAll(c);
        PendingResult pending = goAsync();
        BatteryHealth.sync(c, () -> {
            if (pending != null) pending.finish();
        });
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) {
        update(c, m, id, BatteryStore.forecast(c));
    }

    @Override
    public void onReceive(Context c, Intent intent) {
        super.onReceive(c, intent);
        if (ACTION_FIX.equals(intent.getAction())) fix(c, intent.getIntExtra("way", 0));
    }

    static void fix(Context c, int way) {
        if (way != 1 && way != -1) return;
        String says = BatteryStore.fix(c, way, System.currentTimeMillis());
        updateAll(c);
        Toast.makeText(c.getApplicationContext(), says, Toast.LENGTH_SHORT).show();
    }

    static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, BatteryWidgetProvider.class));
        if (ids.length == 0) return;
        BatteryModel.Forecast f = BatteryStore.forecast(c);
        for (int id : ids) update(c, m, id, f);
    }

    private static void update(Context c, AppWidgetManager m, int id, BatteryModel.Forecast f) {
        if (Build.VERSION.SDK_INT >= 31) {
            Map<SizeF, RemoteViews> map = new HashMap<>();
            for (int i = 0; i < LAYOUT.length; i++) map.put(new SizeF(FROM[i][0], FROM[i][1]), build(c, i, f, System.currentTimeMillis()));
            m.updateAppWidget(id, new RemoteViews(map));
        } else {
            m.updateAppWidget(id, build(c, SMALL, f, System.currentTimeMillis()));
        }
    }

    static RemoteViews build(Context c, int size, BatteryModel.Forecast f, long now) {
        RemoteViews v = new RemoteViews(c.getPackageName(), LAYOUT[size]);
        boolean allowed = BatteryHealth.has(c, BatteryHealth.SLEEP);
        v.setTextViewText(R.id.battery_hero, f.ready ? String.valueOf(Math.round(f.now)) : allowed ? "Veri yok" : "İzin ver");
        if (size != MINI) v.setTextViewText(R.id.battery_sub, f.ready ? why(f, now) : allowed ? "Fitbit uykusu yok" : "Dokun ve aç");
        if (size != MINI && size != FLAT) v.setTextViewText(R.id.battery_trend, f.ready ? trend(f) : "");
        if (size != WIDE) {
            v.setImageViewResource(R.id.battery_gauge, f.now >= 50 ? R.drawable.battery_fill_full : f.now >= 25 ? R.drawable.battery_fill_half : R.drawable.battery_fill_low);
            v.setInt(R.id.battery_gauge, "setImageLevel", f.ready ? (int) Math.max(600, Math.round(f.now * 100)) : 0);
        }
        if (size != MINI && size != FLAT && size != LOW) {
            for (int i = 0; i < BAR.length; i++) {
                v.setImageViewResource(BAR[i], bar(f.kinds[i]));
                v.setInt(BAR[i], "setImageLevel", f.ready ? (int) Math.max(500, Math.round(f.bars[i] * 100)) : 500);
            }
            v.setContentDescription(R.id.battery_chart, f.ready ? "Son 24 saat, şu an " + Math.round(f.now) : "Henüz veri yok");
        }
        if (size == WIDE || size == TALL || size == LARGE) {
            for (int i = 0; i < HOUR.length; i++) v.setTextViewText(HOUR[i], f.ready ? String.format(Locale.ROOT, "%02d", local(f.barStart + i * 4 * BatteryModel.HOUR).getHour()) : "");
        }
        if (size == LARGE) {
            String[][] facts = facts(f);
            for (int i = 0; i < FACT.length; i++) {
                v.setTextViewText(FACT_NAME[i], f.ready ? facts[i][0] : "");
                v.setTextViewText(FACT[i], f.ready ? facts[i][1] : "");
            }
        }
        PendingIntent open = PendingIntent.getActivity(c, 740, new Intent(c, BatteryActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(android.R.id.background, open);
        if (size == WIDE || size == TALL || size == LARGE) {
            v.setOnClickPendingIntent(R.id.battery_more, f.ready ? fixIntent(c, 741, 1) : open);
            v.setOnClickPendingIntent(R.id.battery_less, f.ready ? fixIntent(c, 742, -1) : open);
        }
        return v;
    }

    private static PendingIntent fixIntent(Context c, int code, int way) {
        return PendingIntent.getBroadcast(c, code, new Intent(c, BatteryWidgetProvider.class).setAction(ACTION_FIX).putExtra("way", way), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static int bar(int kind) {
        switch (kind) {
            case BatteryModel.SLEEP: return R.drawable.battery_bar_sleep;
            case BatteryModel.SPORT: return R.drawable.battery_bar_sport;
            case BatteryModel.TENSE: return R.drawable.battery_bar_tense;
            case BatteryModel.GUESS: return R.drawable.battery_bar_guess;
            default: return R.drawable.battery_bar_normal;
        }
    }

    static String trend(BatteryModel.Forecast f) {
        return f.change > 1 ? "↑ doluyor" : f.change < -1 ? "↓ düşüyor" : "→ sabit";
    }

    static boolean stale(BatteryModel.Forecast f, long now) {
        return now - f.lastPulse > STALE;
    }

    /** Tek satır sebep. Önce veri eksiği, sonra en çok yiyen. */
    static String why(BatteryModel.Forecast f, long now) {
        if (!f.fresh && now - f.woke < 14 * BatteryModel.HOUR) return "Gece verisi bekleniyor";
        if (stale(f, now)) return f.lastPulse == 0 ? "Nabız verisi yok" : "Son nabız " + clock(f.lastPulse);
        String morning = "Sabah " + Math.round(f.morning);
        if (f.sport >= 8 && f.sport >= f.tense) return morning + ", spor " + eaten(f.sport);
        if (f.tense >= 8) return morning + ", yüksek nabız " + eaten(f.tense);
        if (f.move >= 12) return morning + ", hareket " + eaten(f.move);
        double all = f.sport + f.move + f.tense + f.rest;
        return all < 3 ? morning + " ile kalktın" : morning + ", gün " + eaten(all);
    }

    private static String eaten(double v) {
        return Math.round(v) + " yedi";
    }

    /** Bugünün dökümü: ad, değer. */
    static String[][] facts(BatteryModel.Forecast f) {
        return new String[][] {{"Sabahki pil", String.valueOf(Math.round(f.morning))}, {"Spor ve hareket", minus(f.sport + f.move)},
            {"Otururken yüksek nabız", minus(f.tense)}, {"Günün kendisi", minus(f.rest)}};
    }

    private static String minus(double v) {
        long n = Math.round(v);
        return n == 0 ? "0" : "−" + n;
    }

    static ZonedDateTime local(long at) {
        return Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault());
    }

    static String clock(long at) {
        ZonedDateTime t = local(at);
        return String.format(Locale.ROOT, "%02d:%02d", t.getHour(), t.getMinute());
    }
}
