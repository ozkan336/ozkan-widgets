package com.ozkan.widgets.wave;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeMap;

/**
 * Günün enerji dalgası, saf Java (Android yok). Rise'ın dilimleri: mahmurluk, sabah zirvesi, öğle dibi, akşam zirvesi, yavaşlama, uyku penceresi.
 * Eğri SAFTE'den (WaveSafte) gelir: uyku deposu Fitbit uykusundan, vücut saati adımdan (WaveClock), adım yoksa SAFTE'nin kendi uyku kuralından.
 * Bir tahmindir, ölçüm değildir. Puan üretmez: yükseklik sadece çizim içindir.
 *
 * Zirve ve dip eğrinin kendi tepeleri; dilimin sınırı EDGE ve DIP_EDGE ile çizilir. Mahmurluk Rise'daki gibi 90 dakika.
 * Geç kalkınca sabah zirvesi uykuda kalmış olabilir: o dilim boş kalır (Rise da böyle yapar).
 */
final class WaveModel {
    private WaveModel() {}

    static final long MIN = 60_000L, HOUR = 60 * MIN, DAY = 24 * HOUR;
    /** Dilimler, gün sırasıyla. RISING ve FALLING ara geçişlerdir, listede gösterilmez. */
    static final int GROGGY = 0, RISING = 1, PEAK = 2, FALLING = 3, DIP = 4, RECOVER = 5, EVENING = 6, WIND = 7, WINDOW = 8, LATE = 9;

    /** Dilimin sınırı: tepe ile dip arasındaki farkın bu kadarı içinde kalan kısım. Zirve geniş, dip dar. */
    private static final double EDGE = 0.3, DIP_EDGE = 0.2;
    /** Uyku penceresinin ortası, akrofazdan bu kadar saat sonra: düzenli 8 saat uyuyanın yatış saatidir. */
    private static final double TOP_TO_BED = 5;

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
        long peak, dip, evening;   // tepe ve dibin tam yeri, o dilim yoksa 0
        double[] effect = {0};     // SAFTE eğrisi, kalkıştan başlayarak 5 dakikada bir
        double low, high;          // eğrinin günlük uçları

        int phase(long now) {
            int p = GROGGY;
            for (int i = 1; i < from.length; i++) if (now >= from[i]) p = i;
            return p;
        }

        boolean has(int phase) {
            return from[phase + 1] > from[phase];
        }

        /** 0..1, çizim için. Az uyuyunca bütün dalga alçalır. */
        double level(long now) {
            double at = Math.max(0, Math.min(effect.length - 1, (now - wake) / (double) (WaveSafte.STEP * MIN)));
            int i = (int) Math.min(effect.length - 2, at);
            double e = i < 0 ? effect[0] : effect[i] + (effect[i + 1] - effect[i]) * (at - i);
            // Karesi alınır: dip gözle seçilsin. Tepelerin ve dibin yerini değiştirmez, sayı olarak hiçbir yerde gösterilmez.
            double part = clamp((e - low) / Math.max(1, high - low), 0, 1);
            return (0.05 + 0.92 * part * part) * clamp(1 - (96 - high) * 0.025, 0.6, 1);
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

    /** offset: yerel saat farkı, ms. lows: WaveClock'un ısı dipleri, adım yoksa boş. */
    static Wave of(List<Night> nights, long now, int offset, List<Long> lows) {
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
        int usualAsleep = (int) Math.round(median(lengths));

        // Bugünün gecesi gelmediyse: her zamanki kalkışa yarım saat geçene kadar dün sürüyor demektir, sonra her zamanki kalkış varsayılır.
        long day = today;
        if (!all.containsKey(today) && now < today * DAY - offset + (long) ((usualWake + 30) * MIN)) day = today - 1;
        w.fresh = all.containsKey(day);

        // Üç hafta: eksik geceler ve verinin öncesi her zamanki gece sayılır.
        List<WaveSafte.Sleep> sleeps = new ArrayList<>();
        for (long d = day - 21; d <= day; d++) {
            Night n = all.get(d);
            if (n == null) n = new Night(d, usualAsleep, (int) Math.round(usualWake), 30);
            long wake = d * DAY - offset + n.wake * MIN, bed = wake - (n.asleep + n.awake) * MIN;
            if (!sleeps.isEmpty()) bed = Math.max(bed, sleeps.get(sleeps.size() - 1).wake + HOUR);
            if (bed < wake) sleeps.add(new WaveSafte.Sleep(bed, wake, n.asleep / (double) Math.max(1, n.asleep + n.awake)));
            w.asleep = n.asleep;
        }
        w.wake = sleeps.get(sleeps.size() - 1).wake;

        List<Long> tops = tops(sleeps, lows, w);
        long top = 0;
        for (long t : tops) if (t > w.wake - 6 * HOUR && top == 0) top = t;
        long window = top + (long) (TOP_TO_BED * HOUR);
        w.effect = WaveSafte.run(sleeps, tops, Math.max(window + 2 * HOUR, w.wake + 4 * HOUR));
        slice(w, window);
        return w;
    }

    /** Akrofazlar. Adım saati varsa o, uyku kuralından en çok 3 saat uzaklaşabilir. */
    private static List<Long> tops(List<WaveSafte.Sleep> sleeps, List<Long> lows, Wave w) {
        List<Long> own = WaveSafte.topsFromSleep(sleeps), out = new ArrayList<>();
        for (long t : own) {
            long best = Long.MAX_VALUE;
            for (long l : lows) {
                long at = l + (long) (WaveSafte.LOW_TO_TOP * HOUR);
                if (Math.abs(at - t) < 9 * HOUR && Math.abs(at - t) < Math.abs(best - t)) best = at;
            }
            w.clocked = best != Long.MAX_VALUE;
            out.add(w.clocked ? Math.max(t - 3 * HOUR, Math.min(t + 3 * HOUR, best)) : t);
        }
        // Yarınki: adım saatinin tahmini, yoksa aynı saat.
        long last = out.get(out.size() - 1), next = last + DAY;
        for (long l : lows) {
            long at = l + (long) (WaveSafte.LOW_TO_TOP * HOUR);
            if (w.clocked && Math.abs(at - last - DAY) < 3 * HOUR) next = at;
        }
        out.add(next);
        return out;
    }

    /** Eğriyi Rise'ın dilimlerine böler. */
    private static void slice(Wave w, long window) {
        double[] e = w.effect;
        int bed = (int) Math.min(e.length - 1, Math.max(1, (window - w.wake) / (WaveSafte.STEP * MIN)));
        // Akşam zirvesi son tepedir; ondan önceki en derin çukur dip, çukurdan önceki tepe sabah zirvesi.
        int evening = 0, dip = -1, peak = -1;
        for (int i = 1; i < bed; i++) if (e[i] >= e[i - 1] && e[i] > e[i + 1]) evening = i;
        for (int i = 1; i < evening; i++) if (e[i] <= e[i - 1] && e[i] < e[i + 1] && (dip < 0 || e[i] < e[dip])) dip = i;
        if (dip > 0) for (int i = 1; i < dip; i++) if (e[i] >= e[i - 1] && e[i] > e[i + 1] && (peak < 0 || e[i] > e[peak])) peak = i;
        if (peak < 0 || e[peak] - e[dip] < 0.2) peak = dip = -1;

        int groggy = 90 / WaveSafte.STEP;
        int[] at = new int[10];
        if (peak > 0) {
            double top = e[peak] - EDGE * (e[peak] - e[dip]), bottom = e[dip] + DIP_EDGE * (Math.min(e[peak], e[evening]) - e[dip]);
            at[PEAK] = Math.max(groggy, edge(e, peak, -1, top, true));
            at[FALLING] = Math.max(at[PEAK], edge(e, peak, 1, top, true));
            at[DIP] = Math.max(at[FALLING], edge(e, dip, -1, bottom, false));
            at[RECOVER] = Math.max(at[DIP], edge(e, dip, 1, bottom, false));
        } else {
            at[PEAK] = at[FALLING] = at[DIP] = at[RECOVER] = groggy;
        }
        double drop = dip > 0 ? EDGE * (e[evening] - e[dip]) : 1;
        at[RISING] = groggy;
        at[EVENING] = Math.max(at[RECOVER], edge(e, evening, -1, e[evening] - drop, true));
        at[WIND] = Math.max(at[EVENING], edge(e, evening, 1, e[evening] - drop, true));
        int half = 30 / WaveSafte.STEP;
        at[WINDOW] = Math.max(at[WIND], bed - half);
        at[LATE] = at[WINDOW] + 2 * half;
        for (int i = 0; i < at.length; i++) w.from[i] = five(w.wake + at[i] * (long) WaveSafte.STEP * MIN);
        w.from[GROGGY] = w.wake;
        w.peak = w.has(PEAK) ? w.wake + Math.max(peak, at[PEAK]) * (long) WaveSafte.STEP * MIN : 0;
        w.dip = w.has(DIP) ? w.wake + dip * (long) WaveSafte.STEP * MIN : 0;
        w.evening = w.has(EVENING) ? w.wake + Math.max(evening, at[EVENING]) * (long) WaveSafte.STEP * MIN : 0;
        w.end = w.from[LATE] + HOUR;
        w.low = Double.MAX_VALUE;
        w.high = -Double.MAX_VALUE;
        for (int i = 0; i < e.length && w.wake + i * (long) WaveSafte.STEP * MIN <= w.end; i++) {
            w.low = Math.min(w.low, e[i]);
            w.high = Math.max(w.high, e[i]);
        }
    }

    /** at'ten yön boyunca eğri sınırı geçene kadar yürür. */
    private static int edge(double[] e, int at, int way, double limit, boolean above) {
        int i = at;
        while (i + way >= 0 && i + way < e.length && (above ? e[i + way] >= limit : e[i + way] <= limit)) i += way;
        return i;
    }

    /** Beş dakikaya yuvarlar: tahmin dakikası dakikasına bilinmez. */
    private static long five(long at) {
        return Math.round(at / (5.0 * MIN)) * 5 * MIN;
    }
}
