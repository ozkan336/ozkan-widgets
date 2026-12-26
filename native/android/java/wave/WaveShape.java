package com.ozkan.widgets.wave;

import java.util.ArrayList;
import java.util.List;

/**
 * Dalganın çizilen hali, saf Java. Saatler WaveModel'den gelir; tepeler ve dip burada bilerek sivriltilir, dilimler renklerini burada alır.
 * Renkler Özkan'ın seçimi (26 Aralık 2026): zirve sarı turuncu, dip mercan, uyku mor. Işığın ortası çizginin kendi rengidir, lacivert zemine
 * turuncu ve morumsu tonlardan geçerek söner. Sarıyı doğrudan koyuya söndürme: arada yeşilimsi çamur rengi çıkıyor.
 */
final class WaveShape {
    /** Dilim sınırları: tek sıradakiler (1, 3, 5, 7) zirve, dip, 2. zirve, uyku; çiftler aradaki geçişler. Boş dilimde iki sınır aynıdır. */
    final long[] edge = new long[10];
    private final List<Long> at = new ArrayList<>();
    private final List<Double> tall = new ArrayList<>();
    private final double height;

    static final int GROUND = 0x17213B;
    private static final int NEUTRAL = 0, PEAK = 1, DIP = 2, SLEEP = 3, DUSK = 4;
    static final int[] LINE = {0xA9A9B2, 0xFFC95C, 0xFF8579, 0x9A9CFF, 0xF79A8C};
    static final int[] LATER = {0x6B7698, 0xC08A5A, 0xB56A70, 0x7C80C8, 0xA67088};
    static final int[] UNDER = {0x8A8A93, 0xFF9A2E, 0xFF7466, 0x8A8CFF, 0xF08A80};
    /** Işığın halkaları, içten dışa. Sıra LINE ile aynı. */
    static final float[] RING = {0, 0.19f, 0.36f, 0.51f, 0.66f, 0.81f, 0.92f};
    static final int[][] GLOW = {
        {0x9AA3BE, 0xFFD27A, 0xFF9C8E, 0xB4B8FF, 0xFFB4A0}, {0x7F89A8, 0xFFC463, 0xF58A80, 0x9A9EF5, 0xEE9C98}, {0x626C8E, 0xFFA552, 0xCC6C74, 0x7579D2, 0xBE7C94},
        {0x475173, 0xEC7C4C, 0x94506C, 0x5458A4, 0x8A628C}, {0x333C5C, 0xB4545A, 0x5F3D61, 0x3C427C, 0x5D4B78}, {0x262F4C, 0x6B3A5C, 0x3A2F52, 0x2A315E, 0x3D3A62},
        {0x1C2541, 0x33294B, 0x242845, 0x1F284A, 0x262C4D}};

    WaveShape(WaveModel.Wave w) {
        int[] from = {WaveModel.GROGGY, WaveModel.PEAK, WaveModel.FALLING, WaveModel.DIP, WaveModel.RECOVER, WaveModel.EVENING, WaveModel.WIND, WaveModel.WINDOW, WaveModel.LATE};
        for (int i = 0; i < from.length; i++) edge[i] = w.from[from[i]];
        edge[9] = edge[8] + 30 * WaveModel.MIN;
        height = Math.max(0.6, Math.min(1, 1 - (96 - w.high) * 0.025));
        add(edge[0], w.peak > 0 ? 0.2 : 0.55);
        if (w.peak > 0) add(w.peak, 0.94);
        if (w.dip > 0) add(w.dip, 0.27);
        if (w.evening > 0) add(w.evening, 1);
        add(edge[7], 0.32);
        add(edge[9], 0.12);
    }

    private void add(long t, double v) {
        if (!at.isEmpty() && t <= at.get(at.size() - 1)) return;
        at.add(t);
        tall.add(v);
    }

    long start() {
        return edge[0];
    }

    long end() {
        return edge[9];
    }

    private double raw(long t) {
        int n = at.size();
        if (t <= at.get(0)) return tall.get(0);
        if (t >= at.get(n - 1)) return tall.get(n - 1);
        int i = 0;
        while (t > at.get(i + 1)) i++;
        double x = (t - at.get(i)) / (double) (at.get(i + 1) - at.get(i)), a = tall.get(i), b = tall.get(i + 1);
        return a + (b - a) * (0.5 * x + 0.5 * x * x * (3 - 2 * x));
    }

    /** 0..1. Uçlar yarım saatlik yumuşatmayla yuvarlanır. */
    double level(long t) {
        double sum = 0, all = 0;
        for (int d = -32; d <= 32; d += 4) {
            double k = Math.exp(-d * d / 420.0);
            sum += k * raw(t + d * WaveModel.MIN);
            all += k;
        }
        return sum / all * height;
    }

    /** İçinde olunan dilim, 0..8. */
    int segment(long t) {
        int j = 0;
        for (int i = 1; i < 9; i++) if (t >= edge[i]) j = i;
        return j;
    }

    boolean has(int segment) {
        return edge[segment + 1] > edge[segment];
    }

    static int kind(int segment) {
        return segment == 1 || segment == 5 ? PEAK : segment == 3 ? DIP : segment == 7 ? SLEEP : NEUTRAL;
    }

    /** Renk durakları: {zaman, renk sırası}. Dilimin içi tek renk, geçişler aradadır. */
    List<long[]> stops() {
        List<long[]> out = new ArrayList<>();
        out.add(new long[] {edge[0], NEUTRAL});
        for (int s = 1; s < 9; s += 2) {
            if (!has(s)) continue;
            if (s == 7 && has(5)) out.add(new long[] {(edge[6] + edge[7]) / 2, DUSK});
            out.add(new long[] {edge[s], kind(s)});
            out.add(new long[] {edge[s + 1], kind(s)});
        }
        out.add(new long[] {edge[9], SLEEP});
        return out;
    }

    int color(int[] palette, long t) {
        List<long[]> s = stops();
        long[] a = s.get(0);
        if (t <= a[0]) return palette[(int) a[1]];
        for (long[] b : s) {
            if (t <= b[0]) return mix(palette[(int) a[1]], palette[(int) b[1]], b[0] == a[0] ? 1 : (t - a[0]) / (double) (b[0] - a[0]));
            a = b;
        }
        return palette[(int) a[1]];
    }

    static int mix(int a, int b, double x) {
        int out = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int p = a >> shift & 255, q = b >> shift & 255;
            out |= (int) Math.round(p + (q - p) * x) << shift;
        }
        return out;
    }

    /** Işık: {güç 0..1, yarıçapın genişliğe oranı}. Zirvede en canlı, girerken açılır, çıkarken kısılır. */
    double[] light(long now) {
        long t = Math.max(edge[0], Math.min(edge[9], now));
        int s = segment(t);
        double[] quiet = {0.61, 0.37};
        if (s == 7 || s == 8) return new double[] {0.87, 0.47};
        if (s == 3) return new double[] {0.82, 0.43};
        long in = Math.min(t - edge[s], edge[s + 1] - t);
        double soft = Math.max(0, Math.min(1, in / (20.0 * WaveModel.MIN)));
        if (s == 1 || s == 5) return new double[] {0.9 + 0.1 * soft, 0.5 + 0.114 * soft};
        if (s == 0) {
            double x = Math.min(1, (t - edge[0]) / (double) Math.max(1, edge[1] - edge[0]));
            return new double[] {quiet[0] + 0.26 * x, quiet[1] + 0.13 * x};
        }
        return new double[] {0.86, 0.46};
    }
}
