package com.ozkan.widgets.sleep;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.util.SizeF;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.Toast;

import com.ozkan.widgets.R;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Uyku borcu widget'ı: borç, son 14 gece, bu gece yatış. Her boyut için ayrı düzen (native/gen_sleep_layouts.py). */
public class SleepWidgetProvider extends AppWidgetProvider {
    static final String ACTION_REFRESH = "com.ozkan.widgets.sleep.REFRESH";
    private static final Locale TR = Locale.forLanguageTag("tr");

    static final int MINI = 0, FLAT = 1, LOW = 2, SMALL = 3, WIDE_LOW = 4, WIDE = 5, TALL = 6, LARGE = 7, TALL_HIGH = 8;
    static final int[] LAYOUT = {R.layout.sleep_mini, R.layout.sleep_flat, R.layout.sleep_low, R.layout.sleep_small,
        R.layout.sleep_wide_low, R.layout.sleep_wide, R.layout.sleep_tall, R.layout.sleep_large, R.layout.sleep_tall};
    /** Düzenin seçildiği en küçük hücre, dp. */
    static final float[][] FROM = {{40, 40}, {220, 40}, {40, 100}, {100, 140}, {220, 100}, {240, 160}, {100, 270}, {240, 270}, {100, 360}};

    private static final int[] BAR = {R.id.sleep_bar_0, R.id.sleep_bar_1, R.id.sleep_bar_2, R.id.sleep_bar_3, R.id.sleep_bar_4, R.id.sleep_bar_5, R.id.sleep_bar_6,
        R.id.sleep_bar_7, R.id.sleep_bar_8, R.id.sleep_bar_9, R.id.sleep_bar_10, R.id.sleep_bar_11, R.id.sleep_bar_12, R.id.sleep_bar_13};
    private static final int[] DAY = {R.id.sleep_day_0, R.id.sleep_day_1, R.id.sleep_day_2, R.id.sleep_day_3, R.id.sleep_day_4, R.id.sleep_day_5, R.id.sleep_day_6,
        R.id.sleep_day_7, R.id.sleep_day_8, R.id.sleep_day_9, R.id.sleep_day_10, R.id.sleep_day_11, R.id.sleep_day_12, R.id.sleep_day_13};
    private static final int[] FACT_NAME = {R.id.sleep_fact_name_0, R.id.sleep_fact_name_1, R.id.sleep_fact_name_2};
    private static final int[] FACT_VALUE = {R.id.sleep_fact_value_0, R.id.sleep_fact_value_1, R.id.sleep_fact_value_2};

    @Override
    public void onEnabled(Context c) {
        SleepSyncJob.ensure(c);
    }

    @Override
    public void onDisabled(Context c) {
        SleepSyncJob.cancel(c);
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        SleepSyncJob.ensure(c);
        updateAll(c);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) {
        update(c, m, id, SleepStore.read(c));
    }

    @Override
    public void onReceive(Context c, Intent intent) {
        super.onReceive(c, intent);
        if (!ACTION_REFRESH.equals(intent.getAction())) return;
        SleepSyncJob.ensure(c);
        PendingResult pending = goAsync();
        SleepHealth.sync(c, (ok, changed) -> {
            Toast.makeText(c.getApplicationContext(), !ok ? "Uyku verisi okunamadı" : changed ? "Uyku borcu güncellendi" : "Yeni uyku verisi yok", Toast.LENGTH_SHORT).show();
            pending.finish();
        });
    }

    static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, SleepWidgetProvider.class));
        if (ids.length == 0) return;
        SleepStore.Summary s = SleepStore.read(c);
        for (int id : ids) update(c, m, id, s);
    }

    private static void update(Context c, AppWidgetManager m, int id, SleepStore.Summary s) {
        if (Build.VERSION.SDK_INT >= 31) {
            Map<SizeF, RemoteViews> map = new HashMap<>();
            for (int i = 0; i < LAYOUT.length; i++) map.put(new SizeF(FROM[i][0], FROM[i][1]), build(c, i, s));
            m.updateAppWidget(id, new RemoteViews(map));
        } else {
            m.updateAppWidget(id, build(c, WIDE_LOW, s));
        }
    }

    static RemoteViews build(Context c, int size, SleepStore.Summary s) {
        RemoteViews v = new RemoteViews(c.getPackageName(), LAYOUT[size]);
        boolean ok = s.status == SleepStore.OK;

        v.setTextViewText(R.id.sleep_hero, ok ? units(SleepStore.span(s.debt)) : s.status == SleepStore.NO_PERMISSION ? "İzin ver" : s.status == SleepStore.NO_DATA ? "Veri yok" : s.status == SleepStore.READ_ERROR ? "Okunamadı" : "Olmuyor");
        if (size != MINI && size != FLAT) v.setTextViewText(R.id.sleep_sub, sub(s, size == LOW || size == TALL));
        if (size != MINI && size != LOW) bars(v, s);

        boolean tonight = ok && s.bed >= 0;
        if (size == WIDE || size == LARGE) v.setTextViewText(R.id.sleep_need_tag, SleepStore.span(s.need).replace(" dk", ""));
        if (size == WIDE) {
            v.setTextViewText(R.id.sleep_bed_name, tonight ? "Bu gece yatış" : "");
            v.setTextViewText(R.id.sleep_bed, tonight ? SleepStore.clock(s.bed) : "");
            v.setTextViewText(R.id.sleep_bed_note, tonight ? (s.debtAfter == 0 ? (s.debt == 0 ? "borcun yok" : "borç biter") : "borç " + SleepStore.span(s.debtAfter)) : "");
        }
        if (size == LARGE) {
            for (int i = 0; i < DAY.length; i++) {
                LocalDate d = LocalDate.ofEpochDay(s.anchor - (SleepStore.NIGHTS - 1 - i));
                v.setTextViewText(DAY[i], d.getDayOfWeek().getDisplayName(TextStyle.NARROW, TR));
            }
            fact(v, 0, "Bu gece yatış", tonight ? SleepStore.clock(s.bed) : "Henüz yok");
            fact(v, 1, "Yatarsan borç", tonight ? SleepStore.span(s.debtAfter) : "Henüz yok");
            fact(v, 2, ok && s.count < SleepStore.NIGHTS ? s.count + " gece ortalaması" : "Ortalama uyku", ok ? SleepStore.span(s.average) : "Yok");
        }
        if (size == TALL || size == TALL_HIGH) {
            fact(v, 0, "Bu gece yatış", tonight ? SleepStore.clock(s.bed) : "Henüz yok");
            fact(v, 1, "Ortalama", ok ? SleepStore.span(s.average) : "Yok");
            fact(v, 2, "İhtiyaç", SleepStore.span(s.need));
            v.setViewVisibility(R.id.sleep_fact_2, size == TALL ? View.GONE : View.VISIBLE);
        }

        if ((size == TALL || size == TALL_HIGH || size == LARGE) && !tonight && Build.VERSION.SDK_INT >= 31) {
            v.setColor(R.id.sleep_fact_value_0, "setTextColor", R.color.sleep_soft);
        }

        PendingIntent open = PendingIntent.getActivity(c, 700, new Intent(c, SleepActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(android.R.id.background, open);
        if (size == TALL || size == TALL_HIGH || size == LARGE) {
            // İzin yoksa yenileme de izin ekranını açar. Dün gece eksikse ekran önce okur, hâlâ yoksa Google Health'i açar.
            boolean direct = SleepHealth.canReadInBackground(c), missing = direct && s.waiting();
            if (missing) open = PendingIntent.getActivity(c, 702, new Intent(c, SleepActivity.class).putExtra(SleepActivity.FITBIT, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Intent i = new Intent(c, SleepWidgetProvider.class).setAction(ACTION_REFRESH);
            v.setOnClickPendingIntent(R.id.sleep_refresh, direct && !missing ? PendingIntent.getBroadcast(c, 701, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE) : open);
        }
        return v;
    }

    private static void fact(RemoteViews v, int i, String name, String value) {
        v.setTextViewText(FACT_NAME[i], name);
        v.setTextViewText(FACT_VALUE[i], value);
    }

    private static String sub(SleepStore.Summary s, boolean narrow) {
        switch (s.status) {
            case SleepStore.NO_PERMISSION:
                return narrow ? "Dokun ve aç" : "Dokun, uyku iznini aç";
            case SleepStore.NO_DATA:
                return "Google Health'i bağla";
            case SleepStore.READ_ERROR:
                return narrow ? "Dokun ve bak" : "Dokun, sebebine bak";
            case SleepStore.UNSUPPORTED:
                return "Android 14 gerekir";
            default:
                break;
        }
        if (!s.fresh) return "Dün gece bekleniyor";
        String last = SleepStore.span(s.nights[0].asleep);
        return narrow ? "Dün " + last : "Dün gece " + last;
    }

    private static void bars(RemoteViews v, SleepStore.Summary s) {
        double top = s.need / SleepStore.CHART_NEED;
        for (int i = 0; i < BAR.length; i++) {
            SleepStore.Night n = s.status == SleepStore.OK ? s.nights[SleepStore.NIGHTS - 1 - i] : null;
            boolean last = i == BAR.length - 1 && s.fresh;
            v.setImageViewResource(BAR[i], n == null ? R.drawable.sleep_bar_none : last ? R.drawable.sleep_bar_last : n.asleep >= s.need ? R.drawable.sleep_bar_met : R.drawable.sleep_bar_short);
            v.setInt(BAR[i], "setImageLevel", n == null ? 600 : (int) Math.max(600, Math.min(10000, Math.round(n.asleep / top * 10000))));
        }
        v.setContentDescription(R.id.sleep_chart, "Son 14 gece, ortalama " + SleepStore.span(s.average));
    }

    /** "6 sa 20 dk": rakam büyük, birim küçük. */
    static CharSequence units(String span) {
        SpannableString out = new SpannableString(span);
        for (String unit : new String[] {" sa", " dk"}) {
            int at = span.indexOf(unit);
            if (at >= 0) out.setSpan(new RelativeSizeSpan(0.5f), at, at + unit.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return out;
    }
}
