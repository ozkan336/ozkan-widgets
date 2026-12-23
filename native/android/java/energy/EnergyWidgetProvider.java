package com.ozkan.widgets.energy;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.SizeF;
import android.widget.RemoteViews;
import android.widget.Toast;

import com.ozkan.widgets.R;
import com.ozkan.widgets.sleep.SleepBridge;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Enerji widget'ı: şu anki enerji, saat saat tahmin, sıradaki dip ve zirve, 1-5 puan, etiketler. Düzenler: native/gen_energy_layouts.py */
public class EnergyWidgetProvider extends AppWidgetProvider {
    static final String ACTION_REFRESH = "com.ozkan.widgets.energy.REFRESH", ACTION_RATE = "com.ozkan.widgets.energy.RATE", ACTION_TAG = "com.ozkan.widgets.energy.TAG";

    static final int MINI = 0, FLAT = 1, LOW = 2, SMALL = 3, WIDE_LOW = 4, WIDE = 5, TALL = 6, LARGE = 7;
    static final int[] LAYOUT = {R.layout.energy_mini, R.layout.energy_flat, R.layout.energy_low, R.layout.energy_small,
        R.layout.energy_wide_low, R.layout.energy_wide, R.layout.energy_tall, R.layout.energy_large};
    /** Düzenin seçildiği en küçük hücre, dp. */
    static final float[][] FROM = {{40, 40}, {220, 40}, {40, 100}, {120, 155}, {220, 100}, {240, 165}, {120, 350}, {240, 360}};

    /** Grafiğin tepesi: enerji 85'in üstüne nadiren çıkar, boş yer kalmasın. */
    private static final double CHART_TOP = 88;

    private static final int[] BAR = {R.id.energy_bar_0, R.id.energy_bar_1, R.id.energy_bar_2, R.id.energy_bar_3, R.id.energy_bar_4, R.id.energy_bar_5,
        R.id.energy_bar_6, R.id.energy_bar_7, R.id.energy_bar_8, R.id.energy_bar_9, R.id.energy_bar_10, R.id.energy_bar_11,
        R.id.energy_bar_12, R.id.energy_bar_13, R.id.energy_bar_14, R.id.energy_bar_15, R.id.energy_bar_16, R.id.energy_bar_17};
    private static final int[] HOUR = {R.id.energy_hour_0, R.id.energy_hour_1, R.id.energy_hour_2, R.id.energy_hour_3, R.id.energy_hour_4, R.id.energy_hour_5};
    private static final int[] RATE = {R.id.energy_rate_1, R.id.energy_rate_2, R.id.energy_rate_3, R.id.energy_rate_4, R.id.energy_rate_5};
    private static final int[] TAG = {R.id.energy_tag_0, R.id.energy_tag_1, R.id.energy_tag_2, R.id.energy_tag_3, R.id.energy_tag_4, R.id.energy_tag_5};
    private static final int[] TAG_ICON = {R.id.energy_tag_icon_0, R.id.energy_tag_icon_1, R.id.energy_tag_icon_2, R.id.energy_tag_icon_3, R.id.energy_tag_icon_4, R.id.energy_tag_icon_5};
    private static final int[] TAG_LABEL = {R.id.energy_tag_label_0, R.id.energy_tag_label_1, R.id.energy_tag_label_2, R.id.energy_tag_label_3, R.id.energy_tag_label_4, R.id.energy_tag_label_5};
    private static final int[] WHY_NAME = {R.id.energy_why_name_0, R.id.energy_why_name_1, R.id.energy_why_name_2};
    private static final int[] WHY = {R.id.energy_why_0, R.id.energy_why_1, R.id.energy_why_2};

    @Override
    public void onEnabled(Context c) {
        EnergySyncJob.ensure(c);
    }

    @Override
    public void onDisabled(Context c) {
        EnergySyncJob.cancel(c);
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        EnergySyncJob.ensure(c);
        updateAll(c);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) {
        update(c, m, id, EnergyStore.forecast(c));
    }

    @Override
    public void onReceive(Context c, Intent intent) {
        super.onReceive(c, intent);
        String action = intent.getAction();
        if (ACTION_RATE.equals(action)) {
            int value = intent.getIntExtra("value", 0);
            if (value >= 1 && value <= 5) rate(c, value);
        } else if (ACTION_TAG.equals(action)) {
            int tag = intent.getIntExtra("tag", -1);
            if (tag >= 0 && tag < EnergyModel.TAGS) tag(c, tag);
        } else if (ACTION_REFRESH.equals(action)) {
            EnergySyncJob.ensure(c);
            PendingResult pending = goAsync();
            EnergyHealth.sync(c, false, () -> {
                Toast.makeText(c.getApplicationContext(), "Enerji yenilendi", Toast.LENGTH_SHORT).show();
                pending.finish();
            });
        }
    }

    static void rate(Context c, int value) {
        Boolean kept = EnergyStore.rate(c, value);
        EnergyAsk.cancel(c);
        EnergySyncJob.soon(c);
        updateAll(c);
        Toast.makeText(c.getApplicationContext(), kept == null ? "Önce uyku verisi gerekli" : kept ? value + " kaydedildi" : "Puan silindi", Toast.LENGTH_SHORT).show();
    }

    static void tag(Context c, int tag) {
        String says = EnergyStore.tap(c, tag, System.currentTimeMillis());
        EnergySyncJob.soon(c);
        updateAll(c);
        Toast.makeText(c.getApplicationContext(), says, Toast.LENGTH_SHORT).show();
    }

    static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, EnergyWidgetProvider.class));
        if (ids.length == 0) return;
        EnergyModel.Forecast f = EnergyStore.forecast(c);
        for (int id : ids) update(c, m, id, f);
    }

    private static void update(Context c, AppWidgetManager m, int id, EnergyModel.Forecast f) {
        if (Build.VERSION.SDK_INT >= 31) {
            Map<SizeF, RemoteViews> map = new HashMap<>();
            for (int i = 0; i < LAYOUT.length; i++) map.put(new SizeF(FROM[i][0], FROM[i][1]), build(c, i, f));
            m.updateAppWidget(id, new RemoteViews(map));
        } else {
            m.updateAppWidget(id, build(c, WIDE, f));
        }
    }

    static RemoteViews build(Context c, int size, EnergyModel.Forecast f) {
        RemoteViews v = new RemoteViews(c.getPackageName(), LAYOUT[size]);
        boolean allowed = SleepBridge.canRead(c);
        boolean narrow = size == MINI || size == FLAT || size == LOW || size == WIDE_LOW;

        v.setTextViewText(R.id.energy_label, label(f, narrow));
        v.setTextViewText(R.id.energy_hero, f.ready ? String.valueOf(Math.round(f.now)) : allowed ? "Veri yok" : "İzin ver");
        if (size == LOW || size == SMALL || size == WIDE_LOW) {
            v.setTextViewText(R.id.energy_sub, f.ready ? turns(c, f, size != SMALL) : allowed ? "Uyku verisi bekleniyor" : "Dokun ve aç");
        }
        if (size != MINI && size != LOW) bars(v, f);
        if (size == WIDE || size == TALL || size == LARGE) {
            hours(v, f);
            v.setTextViewText(R.id.energy_dip, !f.ready ? "" : f.dip < 0 ? "Geçti" : clock(f.dip));
            v.setTextViewText(R.id.energy_peak, !f.ready ? "" : f.peak < 0 ? "Geçti" : clock(f.peak));
        }
        if (size == LARGE) {
            for (int i = 0; i < WHY.length; i++) {
                EnergyModel.Reason r = i < f.reasons.size() ? f.reasons.get(i) : null;
                v.setTextViewText(WHY_NAME[i], r == null ? "" : reason(r));
                v.setTextViewText(WHY[i], r == null ? "" : signed(r.points));
            }
        }

        PendingIntent open = open(c);
        v.setOnClickPendingIntent(android.R.id.background, open);
        if (size == TALL || size == LARGE) {
            v.setOnClickPendingIntent(R.id.energy_refresh, SleepBridge.canReadInBackground(c) ? broadcast(c, 721, new Intent(ACTION_REFRESH)) : open);
        }
        if (size == SMALL || size == WIDE_LOW || size == WIDE || size == TALL || size == LARGE) {
            for (int i = 0; i < RATE.length; i++) {
                boolean on = f.ratedNow == i + 1;
                v.setInt(RATE[i], "setBackgroundResource", on ? R.drawable.energy_btn_on : R.drawable.energy_btn);
                v.setTextColor(RATE[i], c.getColor(on ? R.color.sleep_on_accent : R.color.sleep_ink));
                v.setOnClickPendingIntent(RATE[i], f.ready ? rateIntent(c, 730 + i, i + 1) : open);
            }
        }
        if (size == WIDE || size == TALL || size == LARGE) {
            List<EnergyModel.Event> events = EnergyStore.events(c);
            long now = System.currentTimeMillis();
            for (int i = 0; i < TAG.length; i++) {
                boolean on = EnergyStore.active(events, i, now);
                int ink = c.getColor(on ? R.color.sleep_on_accent : R.color.sleep_ink);
                v.setInt(TAG[i], "setBackgroundResource", on ? R.drawable.energy_btn_on : R.drawable.energy_btn);
                v.setInt(TAG_ICON[i], "setColorFilter", ink);
                if (size == LARGE) v.setTextColor(TAG_LABEL[i], ink);
                v.setOnClickPendingIntent(TAG[i], broadcast(c, 740 + i, new Intent(ACTION_TAG).putExtra("tag", i)));
            }
        }
        return v;
    }

    static PendingIntent open(Context c) {
        return PendingIntent.getActivity(c, 720, new Intent(c, EnergyActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static PendingIntent rateIntent(Context c, int code, int value) {
        return broadcast(c, code, new Intent(ACTION_RATE).putExtra("value", value));
    }

    private static PendingIntent broadcast(Context c, int code, Intent i) {
        return PendingIntent.getBroadcast(c, code, i.setClass(c, EnergyWidgetProvider.class), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static String label(EnergyModel.Forecast f, boolean narrow) {
        if (!f.ready || narrow) return "Enerji";
        if (!f.fresh) return "Enerji, gece verisi yok";
        return f.weights.count < EnergyModel.LEARNED_AT ? "Enerji, öğreniyor " + f.weights.count + "/" + EnergyModel.LEARNED_AT : "Enerji";
    }

    /** "Dip 14:10, zirve 19:00": hangisi önceyse o başta. */
    private static CharSequence turns(Context c, EnergyModel.Forecast f, boolean one) {
        if (f.dip < 0 && f.peak < 0) return "Zirveler geçti";
        SpannableStringBuilder b = new SpannableStringBuilder();
        boolean dipFirst = f.dip >= 0 && (f.peak < 0 || f.dip < f.peak);
        for (int i = 0; i < 2; i++) {
            boolean dip = (i == 0) == dipFirst;
            long at = dip ? f.dip : f.peak;
            if (at < 0 || one && b.length() > 0) continue;
            if (b.length() > 0) b.append("  ");
            int from = b.length();
            b.append(dip ? "Dip" : "Zirve");
            b.setSpan(new ForegroundColorSpan(c.getColor(dip ? R.color.energy_dip : R.color.energy_peak)), from, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            b.append(" ").append(clock(at));
        }
        return b;
    }

    static int barOf(EnergyModel.Forecast f, long at) {
        return at < 0 ? -1 : (int) Math.floorDiv(at - f.barStart, EnergyModel.HOUR);
    }

    private static void bars(RemoteViews v, EnergyModel.Forecast f) {
        int dip = barOf(f, f.dip), peak = barOf(f, f.peak);
        for (int i = 0; i < BAR.length; i++) {
            int look = !f.ready || i < f.nowBar ? R.drawable.energy_bar_past : i == f.nowBar ? R.drawable.energy_bar_now
                : i == dip ? R.drawable.energy_bar_dip : i == peak ? R.drawable.energy_bar_peak : R.drawable.energy_bar_next;
            v.setImageViewResource(BAR[i], look);
            v.setInt(BAR[i], "setImageLevel", f.ready ? (int) Math.max(500, Math.min(10000, Math.round(f.bars[i] / CHART_TOP * 10000))) : 500);
        }
        v.setContentDescription(R.id.energy_chart, f.ready ? "Saat saat enerji tahmini, şu an " + Math.round(f.now) : "Henüz tahmin yok");
    }

    private static void hours(RemoteViews v, EnergyModel.Forecast f) {
        for (int i = 0; i < HOUR.length; i++) {
            v.setTextViewText(HOUR[i], f.ready ? String.format(Locale.ROOT, "%02d", local(f.barStart + i * 3 * EnergyModel.HOUR).getHour()) : "");
        }
    }

    static ZonedDateTime local(long at) {
        return Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault());
    }

    static String clock(long at) {
        ZonedDateTime t = local(at);
        return String.format(Locale.ROOT, "%02d:%02d", t.getHour(), t.getMinute());
    }

    static String signed(double v) {
        long n = Math.round(v);
        return n > 0 ? "+" + n : n < 0 ? "−" + -n : "0";
    }

    static String reason(EnergyModel.Reason r) {
        boolean up = r.points > 0;
        if (r.feature >= EnergyModel.BASE) {
            int i = r.feature - EnergyModel.BASE;
            return EnergyModel.TAG_NAME[i / 2] + (i % 2 == 0 ? "" : " sonrası");
        }
        switch (r.feature) {
            case EnergyModel.DEBT: return "Uyku borcu";
            case EnergyModel.SHORT: return "Dün geceki uyku";
            case EnergyModel.HRV: return "Gece HRV'si";
            case EnergyModel.RHR: return "Dinlenik nabız";
            case EnergyModel.STRAIN: return up ? "Sakin nabız" : "Yüksek nabız";
            case EnergyModel.STEPS: return "Bugünkü adım";
            case EnergyModel.MOVE: return "Yeni hareket";
            case EnergyModel.LIGHT: return up ? "Gün ışığı" : "Işık azlığı";
            case EnergyModel.TEMP: return "Hava sıcaklığı";
            default: return "Basınç değişimi";
        }
    }
}
