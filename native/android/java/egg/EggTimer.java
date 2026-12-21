package com.ozkan.widgets.egg;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import com.ozkan.widgets.R;

import java.util.Locale;

/** Yumurta widget'ının verisi ve durumu (SharedPreferences'ta). */
public final class EggTimer {
    private EggTimer() {}

    static final String ACTION_MODE = "com.ozkan.widgets.egg.MODE";
    static final String ACTION_HOME = "com.ozkan.widgets.egg.HOME";
    static final String ACTION_PICK = "com.ozkan.widgets.egg.PICK";
    static final String ACTION_TICK = "com.ozkan.widgets.egg.TICK";

    // Süreler saniye; buzdolabından çıkmış büyük boy yumurta.
    // hot: kaynar suya atınca başlat. cold: soğuk sudan, su kaynayınca başlat.
    static final String[] IDS = {"rafadan", "kayisi", "surulebilir", "kati"};
    static final String[] NAMES = {"Rafadan", "Kayısı", "Sürülebilir", "Katı"};
    static final String[] SHORT = {"Rafadan", "Kayısı", "Sürülür", "Katı"};
    static final String[] NOTES = {"Akışkan sarı", "Jöle gibi sarı", "Krem gibi sarı", "Tam pişmiş"};
    static final int[] HOT = {330, 405, 480, 660};
    static final int[] COLD = {240, 360, 420, 600};
    static final int[] ART = {R.drawable.egg_art_rafadan, R.drawable.egg_art_kayisi, R.drawable.egg_art_surulebilir, R.drawable.egg_art_kati};

    static final class State {
        String mode = "";   // "", "hot", "cold"
        int egg = -1;       // -1: seçilmedi
        long start = 0, end = 0;
    }

    static int index(String id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return i;
        return -1;
    }

    static boolean validMode(String mode) {
        return "hot".equals(mode) || "cold".equals(mode);
    }

    static int seconds(String mode, int i) {
        return "cold".equals(mode) ? COLD[i] : HOT[i];
    }

    static String modeName(String mode) {
        return "cold".equals(mode) ? "Soğuk su" : "Kaynar su";
    }

    static String fmt(int s) {
        return (s / 60) + ":" + String.format(Locale.ROOT, "%02d", s % 60);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("egg_widget", Context.MODE_PRIVATE);
    }

    static State read(Context c) {
        SharedPreferences p = prefs(c);
        State s = new State();
        s.mode = p.getString("mode", "");
        s.egg = p.getInt("egg", -1);
        s.start = p.getLong("start", 0);
        s.end = p.getLong("end", 0);
        if (!validMode(s.mode)) { s.mode = ""; s.egg = -1; }
        if (s.egg < -1 || s.egg >= IDS.length) s.egg = -1;
        return s;
    }

    static void setMode(Context c, String mode) {
        if (!validMode(mode)) mode = "";
        prefs(c).edit().putString("mode", mode).putInt("egg", -1).putLong("start", 0).putLong("end", 0).apply();
        cancelTick(c);
    }

    /** Seçim ekranına döner (mod kalır). */
    static void backToPick(Context c) {
        prefs(c).edit().putInt("egg", -1).putLong("start", 0).putLong("end", 0).apply();
        cancelTick(c);
    }

    static void home(Context c) {
        setMode(c, "");
    }

    static void start(Context c, String mode, int egg) {
        long now = System.currentTimeMillis();
        long end = now + seconds(mode, egg) * 1000L;
        prefs(c).edit().putString("mode", mode).putInt("egg", egg).putLong("start", now).putLong("end", end).commit();
        scheduleTick(c, end);
    }

    private static PendingIntent tickIntent(Context c) {
        Intent i = new Intent(c, EggWidgetProvider.class).setAction(ACTION_TICK);
        return PendingIntent.getBroadcast(c, 900, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Süre bitince widget "Hazır"a geçsin diye. */
    private static void scheduleTick(Context c, long at) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = tickIntent(c);
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            }
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    private static void cancelTick(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(tickIntent(c));
    }

    static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, EggWidgetProvider.class));
        for (int id : ids) EggWidgetProvider.update(c, m, id);
    }
}
