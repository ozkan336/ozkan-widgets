package com.ozkan.widgets.wave;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Vücut saati, saf Java. Jewett, Forger ve Kronauer'in 1999 modeli: ışıkla itilen, kendi 24,2 saatlik salınımı olan bir osilatör.
 * Işık yerine adım verilir: Huang ve ark. 2021 (Sleep, zsab126) adımı 30 / ortalama ile ölçekleyip modeli böyle sınadı,
 * sonuç ışıkla en az aynı çıktı (Apple Watch'lu 15 kişide ortalama hata ~1 saat).
 * Çıktısı vücut ısısının dibe vurduğu anlardır; WaveModel zirve ve dibi buna göre yerleştirir.
 */
final class WaveClock {
    private WaveClock() {}

    static final long SLOT = 10 * WaveModel.MIN;
    static final int PER_DAY = 144, DAYS = 14;
    /** Bundan az adımlı gün, bileklik takılmamış gündür. */
    private static final int WORN = 300, FEWEST = 5;
    private static final double TAU = 24.2, MU = 0.13, G = 19.875, BETA = 0.013, K = 0.55, Q = 1 / 3.0, ALPHA = 0.16, I0 = 9500, P = 0.6, REF = 0.8;

    static final class Rhythm {
        int days;                                       // adımı olan gün
        long last;                                      // son adım verisi, ms
        final List<Long> lows = new ArrayList<>();      // ısının dibe vurduğu anlar, ms; sonuncular tahmin
    }

    /** steps: 10 dakikalık dilim (ms / SLOT) ve adım. offset: yerel saat farkı, ms. */
    static Rhythm of(Map<Long, Integer> steps, long now, int offset) {
        Rhythm out = new Rhythm();
        long shift = offset / SLOT, today = Math.floorDiv(now + offset, WaveModel.DAY), first = today - DAYS, nowSlot = Math.floorDiv(now, SLOT);
        double[][] day = new double[DAYS + 1][PER_DAY];
        double[] total = new double[DAYS + 1];
        long last = Long.MIN_VALUE;
        for (Map.Entry<Long, Integer> e : steps.entrySet()) {
            long local = e.getKey() + shift, d = Math.floorDiv(local, (long) PER_DAY) - first;
            if (d < 0 || d > DAYS || e.getKey() > nowSlot || e.getValue() <= 0) continue;
            day[(int) d][(int) Math.floorMod(local, (long) PER_DAY)] += e.getValue();
            total[(int) d] += e.getValue();
            last = Math.max(last, e.getKey());
        }
        // Her zamanki gün: eksik günün, henüz gelmemiş saatlerin ve yarının yerine geçer. Bugün yarım olduğu için ortalamaya girmez.
        double[] usual = new double[PER_DAY];
        double mean = 0;
        for (int d = 0; d < DAYS; d++) {
            if (total[d] < WORN) continue;
            out.days++;
            for (int i = 0; i < PER_DAY; i++) usual[i] += day[d][i];
        }
        if (out.days < FEWEST) return out;
        out.last = (last + 1) * SLOT;
        for (int i = 0; i < PER_DAY; i++) {
            usual[i] /= out.days;
            mean += usual[i] / PER_DAY;
        }

        double[] s = {-0.10097101, -1.21985662, 0.50529415}; // gece yarısı, 16 saat ışık 8 saat karanlık düzeninde
        for (int loop = 0; loop < 12; loop++) for (int i = 0; i < PER_DAY; i++) step(s, 30 * usual[i] / mean);

        long start = first * PER_DAY - shift;
        double before = s[0], older = s[0], deepest = 0;
        for (long i = 0; i < (DAYS + 3L) * PER_DAY; i++) {
            int d = (int) (i / PER_DAY), b = (int) (i % PER_DAY);
            boolean known = d <= DAYS && start + i <= last && (d == DAYS || total[d] >= WORN);
            step(s, 30 * (known ? day[d][b] : usual[b]) / mean);
            // Gündüzki küçük oynamalar dip değildir (x eksi olmalı); 13 saat içinde iki dip çıkarsa derin olan kalır.
            if (i > 1 && before < older && before <= s[0] && before < -0.3) {
                double bend = older - 2 * before + s[0], fine = bend == 0 ? 0 : (older - s[0]) / (2 * bend);
                long at = (start + i) * SLOT + Math.round(fine * SLOT + REF * WaveModel.HOUR);
                int n = out.lows.size();
                if (n == 0 || at - out.lows.get(n - 1) > 13 * WaveModel.HOUR) out.lows.add(at);
                else if (before < deepest) out.lows.set(n - 1, at);
                else at = -1;
                if (at != -1) deepest = before;
            }
            older = before;
            before = s[0];
        }
        return out;
    }

    /** Bir dilim ilerletir (Runge-Kutta, 5 dakikalık iki adım). */
    private static void step(double[] s, double light) {
        double alpha = ALPHA * Math.pow(Math.max(0, light) / I0, P), h = 1 / 12.0;
        for (int half = 0; half < 2; half++) {
            double[] a = slope(s[0], s[1], s[2], alpha);
            double[] b = slope(s[0] + h / 2 * a[0], s[1] + h / 2 * a[1], s[2] + h / 2 * a[2], alpha);
            double[] c = slope(s[0] + h / 2 * b[0], s[1] + h / 2 * b[1], s[2] + h / 2 * b[2], alpha);
            double[] d = slope(s[0] + h * c[0], s[1] + h * c[1], s[2] + h * c[2], alpha);
            for (int i = 0; i < 3; i++) s[i] += h / 6 * (a[i] + 2 * b[i] + 2 * c[i] + d[i]);
        }
    }

    private static double[] slope(double x, double xc, double n, double alpha) {
        double drive = G * alpha * (1 - n) * (1 - 0.4 * x) * (1 - 0.4 * xc), tau = 24 / (0.99729 * TAU), x3 = x * x * x;
        return new double[] {
            Math.PI / 12 * (xc + MU * (x / 3 + 4 / 3.0 * x3 - 256 / 105.0 * x3 * x3 * x) + drive),
            Math.PI / 12 * (Q * drive * xc - x * (tau * tau + K * drive)),
            60 * (alpha * (1 - n) - BETA * n)};
    }

    // ---------- saklama biçimi: "dilim:adım,dilim:adım" ----------

    static String write(TreeMap<Long, Integer> steps) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<Long, Integer> e : steps.entrySet()) b.append(e.getKey()).append(':').append(e.getValue()).append(',');
        return b.toString();
    }

    static TreeMap<Long, Integer> parse(String raw) {
        TreeMap<Long, Integer> out = new TreeMap<>();
        for (String part : raw.split(",")) {
            int colon = part.indexOf(':');
            if (colon < 1) continue;
            try {
                out.put(Long.parseLong(part.substring(0, colon)), Integer.parseInt(part.substring(colon + 1)));
            } catch (NumberFormatException ignored) {
                // bozuk parça: atla
            }
        }
        return out;
    }
}
