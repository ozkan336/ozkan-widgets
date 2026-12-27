package com.ozkan.widgets.sleep;

import android.content.Context;
import android.content.SharedPreferences;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Uyku borcunun verisi (sadece telefonda, SharedPreferences) ve hesabı. */
public final class SleepStore {
    private SleepStore() {}

    static final int NIGHTS = 14;
    /** Dün gecenin payı %15; her eski gece bir öncekinin 0,872 katı. 14 gecenin toplamı 1 eder. */
    static final double FIRST = 0.15, DECAY = 0.872;
    static final int NEED_MIN = 300, NEED_MAX = 660, NEED_DEFAULT = 480, NEED_STEP = 15;
    /** Grafiğin tepesi = ihtiyaç / 0,74 (gen_sleep_layouts.py NEED_AT ile aynı). */
    static final double CHART_NEED = 0.74;

    static final int OK = 0, NO_PERMISSION = 1, NO_DATA = 2, UNSUPPORTED = 3, READ_ERROR = 4;

    static final class Night {
        final int asleep, wake, awake; // dakika: uyunan, kalkış saati, yatakta uyanık geçen

        Night(int asleep, int wake, int awake) {
            this.asleep = asleep;
            this.wake = wake;
            this.awake = awake;
        }
    }

    /** Widget'ın ve ekranın gösterdiği her şey. */
    static final class Summary {
        int status = NO_PERMISSION;
        int need = NEED_DEFAULT;
        long anchor;                          // pencerenin son gecesi (kalkılan gün)
        boolean fresh;                        // dün gecenin verisi geldi mi
        Night[] nights = new Night[NIGHTS];   // 0: en yeni
        int count, debt, average;
        int bed = -1, debtAfter = -1;         // bu gece önerisi

        /** Sabah oldu ama dün gecenin kaydı yok. Gece 5'ten önce eksik sayılmaz: daha uyunmadı. */
        boolean waiting() {
            return !fresh && (status == OK || status == NO_DATA) && LocalTime.now().getHour() >= 5;
        }
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("sleep_widget", Context.MODE_PRIVATE);
    }

    static int need(Context c) {
        return clampNeed(prefs(c).getInt("need", NEED_DEFAULT));
    }

    static int clampNeed(int v) {
        return Math.max(NEED_MIN, Math.min(NEED_MAX, v));
    }

    static void setNeed(Context c, int minutes) {
        prefs(c).edit().putInt("need", clampNeed(minutes)).apply();
    }

    static String raw(Context c) {
        return prefs(c).getString("nights", "");
    }

    static void save(Context c, int status, Map<Long, Night> nights) {
        SharedPreferences.Editor e = prefs(c).edit().putInt("status", status);
        if (nights != null) {
            StringBuilder b = new StringBuilder();
            for (Map.Entry<Long, Night> n : new TreeMap<>(nights).entrySet()) {
                Night v = n.getValue();
                b.append(n.getKey()).append(':').append(v.asleep).append(':').append(v.wake).append(':').append(v.awake).append(';');
            }
            e.putString("nights", b.toString());
        }
        e.apply();
    }

    static void fitbitDays(Context c, java.util.Set<Long> days) {
        StringBuilder b = new StringBuilder(";");
        for (long d : days) b.append(d).append(';');
        prefs(c).edit().putString("fitbit_days", b.toString()).apply();
    }

    static boolean fromFitbit(Context c, long day) {
        return prefs(c).getString("fitbit_days", ";").contains(";" + day + ";");
    }

    /** Son okumanın izi: ne zaman, kaç kayıt, hangi uygulamalar, hata. Sorun çıkınca ekranda görünür. */
    static void trace(Context c, int records, String sources, String error) {
        prefs(c).edit().putLong("read_at", System.currentTimeMillis()).putInt("read_records", records)
            .putString("read_sources", sources).putString("read_error", error).apply();
    }

    /** Fitbit'in Health Connect'e yazdığı en yeni uykunun bitişi ve yazan uygulama. Kayıt yoksa eldeki kalır. */
    static void fitbitLast(Context c, String app, long end) {
        prefs(c).edit().putString("fitbit_app", app).putLong("fitbit_last", end).apply();
    }

    static String fitbitApp(Context c) {
        return prefs(c).getString("fitbit_app", "com.fitbit.FitbitMobile");
    }

    static long fitbitLast(Context c) {
        return prefs(c).getLong("fitbit_last", 0);
    }

    static long readAt(Context c) {
        return prefs(c).getLong("read_at", 0);
    }

    static int readRecords(Context c) {
        return prefs(c).getInt("read_records", 0);
    }

    static String readSources(Context c) {
        return prefs(c).getString("read_sources", "");
    }

    static String readError(Context c) {
        return prefs(c).getString("read_error", "");
    }

    static Map<Long, Night> parse(String raw) {
        Map<Long, Night> out = new TreeMap<>();
        for (String part : raw.split(";")) {
            String[] f = part.split(":");
            if (f.length != 4) continue;
            try {
                out.put(Long.parseLong(f[0]), new Night(Integer.parseInt(f[1]), Integer.parseInt(f[2]), Integer.parseInt(f[3])));
            } catch (NumberFormatException ignored) {
                // bozuk kayıt: atla
            }
        }
        return out;
    }

    static Summary read(Context c) {
        return summarize(prefs(c).getInt("status", NO_PERMISSION), need(c), parse(raw(c)), LocalDate.now().toEpochDay());
    }

    static Summary summarize(int status, int need, Map<Long, Night> all, long today) {
        Summary s = new Summary();
        s.status = status;
        s.need = need;
        s.fresh = all.containsKey(today);
        s.anchor = s.fresh ? today : today - 1;
        int sum = 0;
        for (int i = 0; i < NIGHTS; i++) {
            Night n = all.get(s.anchor - i);
            s.nights[i] = n;
            if (n == null) continue;
            s.count++;
            sum += n.asleep;
        }
        if (s.count == 0) {
            if (s.status == OK) s.status = NO_DATA;
            return s;
        }
        s.average = Math.round((float) sum / s.count);
        Integer[] slept = new Integer[NIGHTS];
        for (int i = 0; i < NIGHTS; i++) slept[i] = s.nights[i] == null ? null : s.nights[i].asleep;
        s.debt = debt(slept, need);
        if (s.fresh) tonight(s, slept);
        return s;
    }

    /**
     * Gecelerin ağırlıklı ortalama açığı x gece sayısı. Verisi olmayan gece ne borç ne kazanç sayılır.
     * İhtiyaçtan fazla uyku borcu düşürür; borç sıfırın altına inmez.
     */
    static int debt(Integer[] slept, int need) {
        double weight = FIRST, total = 0, gap = 0;
        int n = 0;
        for (Integer minutes : slept) {
            if (minutes != null) {
                gap += weight * (need - minutes);
                total += weight;
                n++;
            }
            weight *= DECAY;
        }
        return n == 0 ? 0 : (int) Math.max(0, Math.round(gap / total * n / 5) * 5); // 5 dakikaya yuvarla
    }

    /** Her zamanki kalkış saatine göre yatış: ihtiyaç + borçtan en çok 1,5 saat. */
    private static void tonight(Summary s, Integer[] slept) {
        List<Integer> wakes = new ArrayList<>();
        int awake = 0;
        for (Night n : s.nights) {
            if (n == null) continue;
            wakes.add(n.wake);
            awake += n.awake;
        }
        if (wakes.size() < 3) return;
        wakes.sort(null);
        int wake = wakes.get(wakes.size() / 2);
        int extra = Math.min(90, (s.debt + 14) / 15 * 15), goal = s.need + extra;
        int bed = wake - goal - Math.min(90, awake / s.count);
        s.bed = Math.floorMod(Math.round(bed / 5f) * 5, 1440);
        Integer[] next = new Integer[NIGHTS];
        next[0] = goal;
        System.arraycopy(slept, 0, next, 1, NIGHTS - 1);
        s.debtAfter = debt(next, s.need);
    }

    static String span(int minutes) {
        int h = minutes / 60, m = minutes % 60;
        return h == 0 ? m + " dk" : m == 0 ? h + " sa" : h + " sa " + m + " dk";
    }

    static String clock(int minutes) {
        return String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60);
    }
}
