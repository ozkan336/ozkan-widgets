package com.ozkan.widgets.wave;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeMap;

/**
 * Günün enerji dalgası, saf Java (Android yok). Rise'ın dilimleri: mahmurluk, sabah zirvesi, öğle dibi, akşam zirvesi, yavaşlama, uyku penceresi.
 * Fitbit uykusu ve adımlarla yürüyen vücut saatinden (WaveClock) çıkan bir tahmindir, ölçüm değildir. Puan üretmez: yükseklik sadece çizim içindir.
 *
 * Saatlerin dayanağı: mahmurluk ~90 dk (Rise yardım sayfası); zirve kalkıştan 2-4 saat, dip 6-8 saat sonra (yaygın aralıklar);
 * akşam zirvesi melatonin başlamadan önce, melatonin kalkıştan ~14 saat sonra başlar (Burgess ve Eastman); pencere, uyku ihtiyacını dolduran yatış saatidir.
 */
final class WaveModel {
    private WaveModel() {}

    static final long MIN = 60_000L, HOUR = 60 * MIN, DAY = 24 * HOUR;
    /** Dilimler, gün sırasıyla. RISING ve FALLING ara geçişlerdir, listede gösterilmez. */
    static final int GROGGY = 0, RISING = 1, PEAK = 2, FALLING = 3, DIP = 4, RECOVER = 5, EVENING = 6, WIND = 7, WINDOW = 8, LATE = 9;

    private static final double PEAK_AT = 3.5, DIP_AT = 7.2, EVENING_AT = 11.3;
    private static final double GROGGY_FOR = 1.5;
    /** Isı dibi, düzenli 8 saat uyuyanda WaveClock'a göre kalkıştan bu kadar saat önce. Modelden ölçüldü. */
    static final double LOW_TO_WAKE = 2.3;

    static final class Night {
        final long day;            // kalkılan gün
        final int asleep, wake, awake; // dakika; wake gece yarısından, yatakta uyanık

        Night(long day, int asleep, int wake, int awake) {
            this.day = day;
            this.asleep = asleep;
            this.wake = wake >= 20 * 60 ? wake - 24 * 60 : wake; // akşam 20'den sonra biten uyku ertesi güne yazılı
            this.awake = awake;
        }
    }

    static final class Wave {
        boolean ready, fresh;      // fresh: bu günün kalkışı ölçüldü, tahmin edilmedi
        boolean clocked;           // vücut saati adımlardan hesaplandı, sadece kalkıştan değil
        long wake, end;            // çizimin iki ucu
        int asleep;                // bu günün gecesi, dakika; tahminse her zamanki
        /** Dilimlerin başlangıcı, GROGGY'den LATE'e. from[i + 1] aynı zamanda i'nin bitişidir. */
        final long[] from = new long[10];
        long peak, dip, evening;   // tepe ve dibin tam yeri
        double height = 1;         // az uyuyunca bütün dalga alçalır
        private final long[] at = new long[8];
        private final double[] level = new double[8];

        int phase(long now) {
            int p = GROGGY;
            for (int i = 1; i < from.length; i++) if (now >= from[i]) p = i;
            return p;
        }

        /** 0..1. Noktalardan geçen, aralarda taşmayan yumuşak eğri (monoton kübik): tepeler ve dip tam yerinde kalır. */
        double level(long now) {
            int n = at.length;
            if (now <= at[0]) return level[0] * height;
            if (now >= at[n - 1]) return level[n - 1] * height;
            int i = 0;
            while (now > at[i + 1]) i++;
            double h = at[i + 1] - at[i], x = (now - at[i]) / h, a = slope(i) * h, b = slope(i + 1) * h, rise = level[i + 1] - level[i];
            return (level[i] + x * (a + x * (3 * rise - 2 * a - b + x * (a + b - 2 * rise)))) * height;
        }

        private double slope(int i) {
            int n = at.length;
            if (i == 0 || i == n - 1) return 0;
            double h0 = at[i] - at[i - 1], h1 = at[i + 1] - at[i], d0 = (level[i] - level[i - 1]) / h0, d1 = (level[i + 1] - level[i]) / h1;
            if (d0 * d1 <= 0) return 0;
            double w0 = 2 * h1 + h0, w1 = h1 + 2 * h0;
            return (w0 + w1) / (w0 / d0 + w1 / d1);
        }
    }

    static double median(List<Integer> v) {
        List<Integer> s = new ArrayList<>(v);
        Collections.sort(s);
        int n = s.size();
        return n % 2 == 1 ? s.get(n / 2) : (s.get(n / 2 - 1) + s.get(n / 2)) / 2.0;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** offset: yerel saat farkı, ms. need: uyku ihtiyacı, dakika. lows: WaveClock'un ısı dipleri, adım yoksa boş. */
    static Wave of(List<Night> nights, long now, int offset, int need, List<Long> lows) {
        Wave w = new Wave();
        long today = Math.floorDiv(now + offset, DAY);
        TreeMap<Long, Night> all = new TreeMap<>();
        for (Night n : nights) if (n.day <= today && n.day > today - 21) all.put(n.day, n);
        if (all.isEmpty()) return w;
        w.ready = true;

        List<Integer> wakes = new ArrayList<>(), lengths = new ArrayList<>();
        for (Night n : all.descendingMap().values()) {
            if (wakes.size() == 14) break;
            wakes.add(n.wake);
            lengths.add(n.asleep);
        }
        double usualWake = median(wakes);

        // Bugünün gecesi gelmediyse: her zamanki kalkışa yarım saat geçene kadar dün sürüyor demektir, sonra her zamanki kalkış varsayılır.
        long day = today;
        if (!all.containsKey(today) && now < today * DAY - offset + (long) ((usualWake + 30) * MIN)) day = today - 1;
        Night night = all.get(day);
        w.fresh = night != null;
        double wake = night != null ? night.wake : usualWake;
        w.asleep = night != null ? night.asleep : (int) Math.round(median(lengths));
        long midnight = day * DAY - offset;
        w.wake = midnight + (long) (wake * MIN);

        // clock: vücut saatine göre kalkış. Zirve ve dip bu sabahki ısı dibinden, akşam zirvesi ve uyku bu geceki dipten çıkar.
        // Adım yoksa: vücut saati tek günde tam kaymaz, her zamanki kalkışla bugünkünün ortası, en çok 2 saat.
        double up = wake / 60, usual = usualWake / 60, clock = usual + clamp((wake - usualWake) / 120, -1.5, 2), later = clock;
        double[] low = {Double.NaN, Double.NaN};
        for (long l : lows) {
            double at = (l - midnight) / (double) HOUR + LOW_TO_WAKE;
            for (int i = 0; i < 2; i++) if (Math.abs(at - 24 * i - usual) < 8 && !(Math.abs(at - 24 * i - usual) >= Math.abs(low[i] - usual))) low[i] = at - 24 * i;
        }
        if (!Double.isNaN(low[0]) && !Double.isNaN(low[1])) {
            w.clocked = true;
            clock = clamp(low[0], usual - 3, usual + 3);
            later = clamp(low[1], usual - 3, usual + 3);
        }
        double peak = Math.max(clock + PEAK_AT, up + 2.4), dip = Math.max(clock + DIP_AT, peak + 2.6), evening = Math.max(later + EVENING_AT, dip + 3);
        double window = Math.max(later + 24 - need / 60.0, evening + 2.6);
        double[] start = {up, up + GROGGY_FOR, peak - 0.9, peak + 1.2, dip - 1.1, dip + 1.1, evening - 1.2, evening + 1.2, window - 0.5, window + 0.5};
        start[2] = Math.max(start[2], start[1]);
        for (int i = 0; i < start.length; i++) w.from[i] = five(midnight, start[i]);
        w.from[0] = w.wake;
        w.peak = five(midnight, peak);
        w.dip = five(midnight, dip);
        w.evening = five(midnight, evening);
        w.end = w.from[LATE] + HOUR;

        // Son gece yarıdan çok, önceki altı gece kalanı kadar etkiler.
        double before = 0;
        int count = 0;
        for (Night n : all.headMap(day, false).descendingMap().values()) {
            if (count == 6) break;
            before += n.asleep;
            count++;
        }
        double slept = count == 0 ? w.asleep : 0.6 * w.asleep + 0.4 * before / count;
        w.height = clamp(0.5 + 0.5 * slept / need, 0.6, 1);

        long[] at = {w.wake, w.from[RISING], w.peak, w.dip, w.evening, w.from[WINDOW], w.from[LATE], w.from[LATE] + 3 * HOUR};
        double[] level = {0.14, 0.62, 0.96, 0.5, 0.9, 0.36, 0.22, 0.04};
        System.arraycopy(at, 0, w.at, 0, at.length);
        System.arraycopy(level, 0, w.level, 0, level.length);
        return w;
    }

    /** Beş dakikaya yuvarlar: tahmin dakikası dakikasına bilinmez. */
    private static long five(long midnight, double hour) {
        return midnight + Math.round(hour * 12) * 5 * MIN;
    }
}
