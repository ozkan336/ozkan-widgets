package com.ozkan.widgets.wave;

import android.app.AlarmManager;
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
import android.util.TypedValue;
import android.widget.RemoteViews;

import com.ozkan.widgets.R;
import com.ozkan.widgets.sleep.SleepBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/** Gün dalgası: Rise'ın enerji takvimi. Fitbit uykusu ve adımdan çıkar. Puan, soru, düğme yok. Düzenler: native/gen_wave_layouts.py */
public class WaveWidgetProvider extends AppWidgetProvider {
    private static final String TICK = "com.ozkan.widgets.wave.TICK";

    static final int MINI = 0, FLAT = 1, SQUARE = 2, WIDE = 3, LARGE = 4;
    static final int[] LAYOUT = {R.layout.wave_mini, R.layout.wave_flat, R.layout.wave_square, R.layout.wave_wide, R.layout.wave_large};
    /** Düzenin seçildiği en küçük hücre, dp. */
    static final float[][] FROM = {{40, 40}, {220, 70}, {100, 100}, {220, 140}, {240, 270}};
    /** Üstteki yazıların yüksekliği, gen_wave_layouts.py ile aynı. Dalga kalan yeri alır, alta yaslıdır. */
    private static final float[] HEAD = {0, 46, 54, 58, 84};
    /** Honor launcher'ı hücreyi ~%10 yüksek bildirir: dalga bildirilenin bu kadarına sığar, yoksa yazının üstüne biner. */
    private static final float TRUE_HEIGHT = 0.89f;

    @Override
    public void onEnabled(Context c) {
        WaveSyncJob.forgetBattery(c);
    }

    @Override
    public void onDisabled(Context c) {
        WaveSyncJob.cancel(c);
        AlarmManager a = c.getSystemService(AlarmManager.class);
        if (a != null) a.cancel(tick(c));
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        updateAll(c);
        WaveSyncJob.ensure(c);
        WaveSyncJob.now(c);
        // Telefonu uyandırmayan alarm: ekran kapalıyken bekler, ekran açılınca noktayı yerine koyar.
        AlarmManager a = c.getSystemService(AlarmManager.class);
        long step = 5 * WaveModel.MIN, now = System.currentTimeMillis();
        if (a != null) a.setRepeating(AlarmManager.RTC, (now / step + 1) * step, step, tick(c));
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) {
        long now = System.currentTimeMillis();
        update(c, m, id, wave(c, now), now);
    }

    @Override
    public void onReceive(Context c, Intent intent) {
        super.onReceive(c, intent);
        if (TICK.equals(intent.getAction())) updateAll(c);
    }

    private static PendingIntent tick(Context c) {
        return PendingIntent.getBroadcast(c, 751, new Intent(c, WaveWidgetProvider.class).setAction(TICK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static WaveModel.Wave wave(Context c, long now) {
        List<WaveModel.Night> nights = new ArrayList<>();
        for (long[] n : SleepBridge.fitbitNights(c)) nights.add(new WaveModel.Night(n[0], (int) n[1], (int) n[2], (int) n[3]));
        int offset = TimeZone.getDefault().getOffset(now);
        return WaveModel.of(nights, now, offset, WaveHealth.rhythm(c, now, offset).lows);
    }

    static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, WaveWidgetProvider.class));
        if (ids.length == 0) return;
        long now = System.currentTimeMillis();
        WaveModel.Wave w = wave(c, now);
        for (int id : ids) update(c, m, id, w, now);
    }

    private static void update(Context c, AppWidgetManager m, int id, WaveModel.Wave w, long now) {
        List<float[]> cells = cells(m.getAppWidgetOptions(id));
        if (Build.VERSION.SDK_INT >= 31) m.updateAppWidget(id, views(c, w, now, cells));
        else m.updateAppWidget(id, build(c, cells.isEmpty() ? WIDE : pick(cells.get(0)), w, now, cells.isEmpty() ? FROM[WIDE] : cells.get(0)));
    }

    /** Her düzen kendi en küçük hücresine bağlıdır, resmi ise ekrandaki gerçek hücreye göre çizilir. */
    static RemoteViews views(Context c, WaveModel.Wave w, long now, List<float[]> cells) {
        Map<SizeF, RemoteViews> map = new HashMap<>();
        for (int i = 0; i < LAYOUT.length; i++) {
            float[] cell = FROM[i];
            for (float[] real : cells) if (pick(real) == i) cell = real;
            map.put(new SizeF(FROM[i][0], FROM[i][1]), build(c, i, w, now, cell));
        }
        return new RemoteViews(map);
    }

    /** Launcher'ın bildirdiği hücreler, dikey ekranınki sonda. */
    private static List<float[]> cells(Bundle o) {
        List<float[]> out = new ArrayList<>();
        int w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH), h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT);
        int narrow = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), high = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT);
        if (w > 0 && h > 0) out.add(new float[] {w, h});
        if (narrow > 0 && high > 0) out.add(new float[] {narrow, high});
        return out;
    }

    /** Android'in seçtiği düzenin aynısı: sığanların en yakını. */
    static int pick(float[] cell) {
        int best = MINI;
        double near = Double.MAX_VALUE;
        for (int i = 0; i < FROM.length; i++) {
            double x = cell[0] - FROM[i][0], y = cell[1] - FROM[i][1];
            if (Math.ceil(cell[0]) + 1 <= FROM[i][0] || Math.ceil(cell[1]) + 1 <= FROM[i][1] || x * x + y * y >= near) continue;
            near = x * x + y * y;
            best = i;
        }
        return best;
    }

    static RemoteViews build(Context c, int size, WaveModel.Wave w, long now, float[] cell) {
        RemoteViews v = new RemoteViews(c.getPackageName(), LAYOUT[size]);
        boolean allowed = SleepBridge.canRead(c);
        v.setTextViewText(R.id.wave_line, w.ready ? WaveText.line(w, now) : allowed ? "Fitbit uykusu yok" : "Uyku izni kapalı");
        v.setTextViewText(R.id.wave_hero, w.ready ? units(WaveText.hero(w, now)) : allowed ? "Veri bekliyor" : "Dokun ve aç");
        if (w.ready) {
            WaveShape s = new WaveShape(w);
            float corner = c.getResources().getDimension(R.dimen.sleep_corner) / c.getResources().getDisplayMetrics().density;
            v.setImageViewBitmap(R.id.wave_glow, WaveDraw.glow(c, s, now, cell[0], cell[1], corner + 1));
            if (size != MINI) {
                float high = Math.max(22, Math.min(cell[1] * 0.68f, cell[1] * TRUE_HEIGHT - HEAD[size]));
                if (Build.VERSION.SDK_INT >= 31) v.setViewLayoutHeight(R.id.wave_chart, high, TypedValue.COMPLEX_UNIT_DIP);
                else high = 90;
                v.setImageViewBitmap(R.id.wave_chart, WaveDraw.chart(c, w, s, now, cell[0], high, corner));
                v.setContentDescription(R.id.wave_chart, WaveText.spoken(w));
            }
        }
        v.setOnClickPendingIntent(android.R.id.background, PendingIntent.getActivity(c, 750, new Intent(c, WaveActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        return v;
    }

    /** "1 sa 35 dk daha": sayılar büyük, birimler küçük. */
    static CharSequence units(String text) {
        if (!Character.isDigit(text.charAt(0))) return text;
        SpannableString out = new SpannableString(text);
        int from = 0;
        for (String word : text.split(" ")) {
            int to = from + word.length();
            if (!Character.isDigit(word.charAt(0))) out.setSpan(new RelativeSizeSpan(0.54f), from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (from > 0) out.setSpan(new RelativeSizeSpan(0.6f), from - 1, from, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            from = to + 1;
        }
        return out;
    }
}
