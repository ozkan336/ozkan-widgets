package com.ozkan.widgets.energy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Saatlik enerji tahmini. Android'e dokunmaz, düz Java ile test edilir.
 *
 * Temel eğri: Three Process Model (Åkerstedt; katsayılar Ingre ve ark. 2014, PLoS ONE 0108679):
 * uyanık kaldıkça azalan S, günlük ritim C, öğle dipini yapan U, sabah mahmurluğu W.
 * Üstüne günün düzeltmeleri biner: enerji = temel + toplam(katsayı x özellik).
 * Her katsayının bir başlangıç tahmini ve belirsizliği var; Özkan'ın 1-5 puanları geldikçe
 * Bayesçi doğrusal regresyonla ona göre kayar. Az puanda başlangıç tahmini, çok puanda veri konuşur.
 */
public final class EnergyModel {
    private EnergyModel() {}

    // ---------- özellikler ----------

    static final int BIAS = 0, PHASE = 1, DIP = 2, SLOPE = 3, DEBT = 4, SHORT = 5, HRV = 6, RHR = 7, STRAIN = 8, STEPS = 9, MOVE = 10, LIGHT = 11, TEMP = 12, PRESSURE = 13;
    /** Buraya kadarı puanla birlikte saklanır. */
    static final int BASE = 14;

    /** Etiketler. Her birinin iki etkisi var: sırasında (tek dokunuşluklarda ilk saat) ve sonrasında. */
    static final int SPORT = 0, CAFFEINE = 1, MEAL = 2, NAP = 3, GAME = 4, MUSIC = 5, TAGS = 6;
    static final String[] TAG_KEY = {"spor", "kafein", "yemek", "sekerleme", "oyun", "muzik"};
    static final String[] TAG_NAME = {"Spor", "Kafein", "Yemek", "Şekerleme", "Oyun", "Müzik"};
    /** Dakika. 0: başı sonu olmayan, tek dokunuşluk etiket. Bitirilmesi unutulan etiket CAP'ten sonra TYPICAL kadar sürmüş sayılır. */
    static final int[] TYPICAL = {75, 0, 0, 25, 90, 120}, CAP = {180, 0, 0, 120, 300, 360};
    /** Etiketin etkisi için başlangıç tahmini yok: sıfırdan başlar, bu genişlikte arar. */
    private static final double TAG_SPREAD = 8;
    static final int K = BASE + 2 * TAGS;
    /** Kayıtlarda bu adlar durur: sırayı değiştirmek serbest, adı değiştirmek eski puanları bozar. */
    static final String[] KEY = {"bias", "phase", "dip", "slope", "debt", "short", "hrv", "rhr", "strain", "steps", "move", "light", "temp", "press"};
    /** Başlangıç tahmini: özelliğin bir birimi enerjiyi kaç puan oynatır. Basınç için kanıt yok, sıfırdan öğrenir. */
    static final double[] PRIOR = Arrays.copyOf(new double[] {0, 0, 1.8, 0, -0.9, 2.5, 3, -2.5, -1.5, -0.3, 3, 2, -1.5, 0}, K);
    static final double[] SPREAD = Arrays.copyOf(new double[] {12, 1.2, 1.2, 6, 0.6, 1.5, 2.5, 2.5, 1.5, 0.4, 2.5, 2, 2, 2}, K);
    static {
        Arrays.fill(SPREAD, BASE, K, TAG_SPREAD);
    }
    /** Tek bir puanın gürültüsü (100 üzerinden): 1-5 yuvarlaması + o anki ruh hali. */
    static final double NOISE = 14;
    /** Eski puanların ağırlığı bu kadar günde üçte bire iner: mevsim ve düzen değişir. */
    private static final double FORGET_DAYS = 120;
    /** Bu kadar puana kadar "öğreniyor" denir. */
    static final int LEARNED_AT = 20;

    /** Bu süre içinde verilen ikinci puan yenisi değil, düzeltmedir. */
    static final long CORRECTS = 15 * 60_000L;

    static final int BARS = 18;
    static final long MIN = 60_000L, HOUR = 3_600_000L, DAY = 86_400_000L;

    // ---------- girdiler ----------

    static final class Night {
        final int asleep, wake, awake; // dakika

        Night(int asleep, int wake, int awake) {
            this.asleep = asleep;
            this.wake = wake;
            this.awake = awake;
        }
    }

    static final class Rating {
        final long at;
        final int value;
        final double base, shown;
        final double[] f;

        Rating(long at, int value, double base, double shown, double[] f) {
            this.at = at;
            this.value = value;
            this.base = base;
            this.shown = shown;
            this.f = f;
        }
    }

    /** Bir etiketin kullanımı. end 0: sürüyor ya da tek dokunuşluk. */
    static final class Event {
        final int tag;
        final long start, end;

        Event(int tag, long start, long end) {
            this.tag = tag;
            this.start = start;
            this.end = end;
        }

        boolean session() {
            return TYPICAL[tag] > 0;
        }

        boolean running(long now) {
            return session() && end == 0 && now - start < CAP[tag] * MIN;
        }
    }

    static final class Inputs {
        long now;
        /** Yerel saat farkı, ms. */
        long offset;
        int need = 480, debt;
        TreeMap<Long, Night> nights = new TreeMap<>();   // kalkılan gün -> gece
        TreeMap<Long, int[]> hours = new TreeMap<>();    // UTC saat numarası -> {ortalama nabız (0: yok), adım}
        TreeMap<Long, Double> hrv = new TreeMap<>();     // gün -> ln(RMSSD)
        TreeMap<Long, Double> rhr = new TreeMap<>();     // gün -> dinlenik nabız
        TreeMap<Long, double[]> weather = new TreeMap<>(); // UTC saat numarası -> {hissedilen, basınç, ışınım}
        List<Rating> ratings = new ArrayList<>();
        List<Event> events = new ArrayList<>();
    }

    /** Öğrenilmiş katsayılar ve kalan belirsizlikleri. */
    static final class Weights {
        double[] mean = PRIOR.clone(), sd = SPREAD.clone();
        int count;
    }

    static final class Reason {
        final int feature;
        final double points;

        Reason(int feature, double points) {
            this.feature = feature;
            this.points = points;
        }
    }

    static final class Forecast {
        boolean ready;          // en az bir gece var
        boolean fresh;          // dün gecenin verisi geldi
        long wake;              // bugünün uyanışı
        long barStart;          // ilk çubuğun saati
        double[] bars = new double[BARS];
        int nowBar;
        double now;
        long dip = -1, peak = -1;
        double dipValue, peakValue;
        double base;            // düzeltmesiz
        double[] f = new double[K];
        List<Reason> reasons = new ArrayList<>();
        Weights weights = new Weights();
        int ratedNow;           // az önce (CORRECTS) verilen puan, yoksa 0
    }

    // ---------- temel eğri ----------

    private static final double LOW = 2.4, HIGH = 14.3, FALL = -0.0353, RISE = -0.3813, PEAK = 16.8;
    /** Model puanını 0-100'e çevirir: iyi bir günün sabah zirvesi ~82, 16 saat sonra yatış ~30. */
    private static final double SCALE = 9.3;

    /** Uykudan kalkınca S: 16 saatlik bir günün ardından bu kadar saat uyku. */
    static double woken(double sleepHours) {
        double tired = LOW + (HIGH - LOW) * Math.exp(FALL * 16);
        return HIGH - (HIGH - tired) * Math.exp(RISE * sleepHours);
    }

    static double dipWave(double clock, double shift) {
        return 0.5 * Math.cos(2 * Math.PI / 12 * (clock - PEAK - shift - 3)) * SCALE;
    }

    /** awake: uyanalı kaç saat. clock: yerel saat. shift: ritmin kaç saat geç olduğu. */
    static double base(double awake, double clock, double sleepHours, double shift) {
        double s = LOW + (woken(sleepHours) - LOW) * Math.exp(FALL * awake);
        double c = 2.5 * Math.cos(2 * Math.PI / 24 * (clock - PEAK - shift));
        double w = -5.72 * Math.exp(-1.51 * awake);
        return 82 + SCALE * (s + c - 0.5 + w - 13) + dipWave(clock, shift);
    }

    // ---------- günün hazırlığı ----------

    /** Bir günün sabit bilgileri: uyanış, uyku, ritim kayması, HRV vb. */
    static final class Day {
        long wake;
        double sleepHours, shift;
        boolean fresh;
        double debt, shortfall, hrv, rhr, still;
    }

    static double median(List<Double> v) {
        if (v.isEmpty()) return Double.NaN;
        List<Double> s = new ArrayList<>(v);
        Collections.sort(s);
        int n = s.size();
        return n % 2 == 1 ? s.get(n / 2) : (s.get(n / 2 - 1) + s.get(n / 2)) / 2;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    static long localDay(Inputs in, long at) {
        return Math.floorDiv(at + in.offset, DAY);
    }

    private static long at(Inputs in, long day, int minute) {
        return day * DAY + minute * MIN - in.offset;
    }

    static Day day(Inputs in) {
        if (in.nights.isEmpty()) return null;
        long today = localDay(in, in.now);
        List<Double> wakes = new ArrayList<>(), slept = new ArrayList<>(), mids = new ArrayList<>();
        for (Map.Entry<Long, Night> e : in.nights.tailMap(today - 14).entrySet()) {
            Night n = e.getValue();
            wakes.add((double) n.wake);
            slept.add((double) n.asleep);
            mids.add(n.wake - (n.asleep + n.awake) / 2.0);
        }
        if (wakes.isEmpty()) return null;
        int usualWake = (int) Math.round(median(wakes));

        Day d = new Day();
        // Uykunun ortası 03:15 olan biri modelin varsaydığı kişi; daha geç yatanın bütün eğrisi geç.
        d.shift = clamp(median(mids) / 60 - 3.25, -3, 6);

        Night n = in.nights.get(today);
        long key = today;
        if (n != null && at(in, today, n.wake) <= in.now) {
            d.fresh = true;
        } else {
            Night before = in.nights.get(today - 1);
            int lastWake = before == null ? usualWake : before.wake;
            if (in.now - at(in, today - 1, lastWake) < 19 * HOUR) {
                // Gece yarısından sonra hâlâ ayakta: gün, dünkü uyanışın devamı.
                key = today - 1;
                d.fresh = before != null;
                n = before != null ? before : new Night((int) Math.round(median(slept)), usualWake, 0);
            } else {
                // Uyumuş ama bilekliğin verisi gelmemiş: her zamanki uyku ve kalkış; daha erkense yeni kalkmıştır.
                int minute = (int) Math.max(0, Math.min(usualWake, (in.now - at(in, today, 0)) / MIN - 30));
                n = new Night((int) Math.round(median(slept)), minute, 0);
            }
        }
        d.wake = at(in, key, n.wake);
        d.sleepHours = n.asleep / 60.0;
        d.debt = clamp(in.debt / 60.0, 0, 14);
        d.shortfall = d.fresh ? clamp((n.asleep - in.need) / 60.0, -4, 1.5) : 0;
        d.hrv = score(in.hrv, key, 0.06);
        d.rhr = score(in.rhr, key, 1.2);
        d.still = stillPulse(in, d.wake);
        return d;
    }

    /** O günün değeri, önceki 30 günün ortalamasından kaç standart sapma uzakta. Az gün varsa 0. */
    static double score(TreeMap<Long, Double> series, long day, double floor) {
        Double v = series.get(day);
        if (v == null) return 0;
        double sum = 0, sq = 0;
        int n = 0;
        for (double x : series.subMap(day - 30, day).values()) {
            sum += x;
            sq += x * x;
            n++;
        }
        if (n < 5) return 0;
        double mean = sum / n, sd = Math.sqrt(Math.max(0, sq / n - mean * mean));
        return clamp((v - mean) / Math.max(floor, sd), -2.5, 2.5);
    }

    /** Hareketsizken her zamanki gündüz nabzı: son iki haftanın az adımlı saatlerinin ortancası. */
    private static double stillPulse(Inputs in, long wake) {
        List<Double> v = new ArrayList<>();
        for (Map.Entry<Long, int[]> e : in.hours.headMap(wake / HOUR).entrySet()) {
            long clock = Math.floorMod(e.getKey() + in.offset / HOUR, 24);
            int[] h = e.getValue();
            if (clock >= 11 && clock <= 22 && h[0] > 0 && h[1] < 300) v.add((double) h[0]);
        }
        return v.size() < 12 ? Double.NaN : median(v);
    }

    // ---------- bir anın özellikleri ----------

    private static double clock(Inputs in, long at) {
        return Math.floorMod(at + in.offset, DAY) / (double) HOUR;
    }

    private static double[] weatherAt(Inputs in, long at) {
        long h = Math.floorDiv(at, HOUR);
        double[] a = in.weather.get(h), b = in.weather.get(h + 1);
        if (a == null) return null;
        if (b == null) return a;
        double t = Math.floorMod(at, HOUR) / (double) HOUR;
        double[] out = new double[a.length];
        for (int i = 0; i < a.length; i++) out[i] = a[i] + (b[i] - a[i]) * t;
        return out;
    }

    static double baseAt(Inputs in, Day d, long at) {
        return base(Math.max(0, at - d.wake) / (double) HOUR, clock(in, at), d.sleepHours, d.shift);
    }

    /** Gelecekteki anlar için nabız ve adım birikimi şu anki değerinde kalır, son hareketin etkisi söner. */
    static double[] features(Inputs in, Day d, long at) {
        double[] f = new double[K];
        if (!in.events.isEmpty()) tags(in.events, usuals(in.events), f, at, in.now);
        double awake = Math.max(0, at - d.wake) / (double) HOUR, clock = clock(in, at);
        f[BIAS] = 1;
        f[PHASE] = base(awake, clock, d.sleepHours, d.shift + 0.5) - base(awake, clock, d.sleepHours, d.shift - 0.5);
        f[DIP] = dipWave(clock, d.shift);
        f[SLOPE] = clamp((awake - 8) / 8, -1, 1.5);
        f[DEBT] = d.debt;
        f[SHORT] = d.shortfall;
        f[HRV] = d.hrv;
        f[RHR] = d.rhr;

        long seen = Math.min(at, in.now);
        double strain = 0, steps = 0;
        for (Map.Entry<Long, int[]> e : in.hours.subMap(Math.floorDiv(d.wake, HOUR), true, Math.floorDiv(seen, HOUR), true).entrySet()) {
            int[] h = e.getValue();
            double part = Math.min(1, (seen - e.getKey() * HOUR) / (double) HOUR);
            steps += h[1] * (e.getKey() == Math.floorDiv(in.now, HOUR) ? 1 : part);
            if (h[0] > 0 && h[1] < 500 && !Double.isNaN(d.still)) strain += part * clamp((h[0] - d.still) / 10.0, -1, 2);
        }
        f[STRAIN] = clamp(strain, -4, 8);
        f[STEPS] = clamp(steps / 1000, 0, 20);
        long hour = Math.floorDiv(seen, HOUR);
        double into = Math.floorMod(seen, HOUR) / (double) HOUR;
        int[] cur = in.hours.get(hour), prev = in.hours.get(hour - 1);
        double recent = (cur == null ? 0 : cur[1] * (hour == Math.floorDiv(in.now, HOUR) ? 1 : into)) + (prev == null ? 0 : prev[1] * (1 - into));
        f[MOVE] = clamp(recent / 1000, 0, 3) * Math.exp(-Math.max(0, at - in.now) / (double) HOUR);

        double[] w = weatherAt(in, at), before = weatherAt(in, at - HOUR), yesterday = weatherAt(in, at - DAY);
        if (w != null) {
            double sun = before == null ? w[2] : (w[2] + before[2]) / 2;
            f[LIGHT] = clamp(sun / 250, 0, 2) - 0.5;
            f[TEMP] = clamp((w[0] - 26) / 5, 0, 3) + clamp((4 - w[0]) / 8, 0, 2);
            if (yesterday != null) f[PRESSURE] = clamp((w[1] - yesterday[1]) / 8, -2, 2);
        }
        return f;
    }

    // ---------- etiketler ----------

    /** Etiketin bu kişide genelde kaç dakika sürdüğü: bitirilmiş kullanımların ortancası, azsa TYPICAL. */
    static double usual(List<Event> events, int tag) {
        List<Double> v = new ArrayList<>();
        for (Event e : events) if (e.tag == tag && e.end > e.start) v.add((e.end - e.start) / (double) MIN);
        return v.size() < 3 ? TYPICAL[tag] : median(v);
    }

    /**
     * f'nin etiket bölümünü o an için doldurur. Puanlar saklanırken etiketler yazılmaz, her seferinde buradan
     * hesaplanır: sonradan eklenen ya da saati düzeltilen etiket eski puanlara da işler.
     */
    static void tags(List<Event> events, double[] usual, double[] f, long at, long now) {
        for (int i = BASE; i < K; i++) f[i] = 0;
        for (Event e : events) {
            if (at < e.start || at - e.start > 16 * HOUR) continue;
            double during, after, m = (at - e.start) / (double) MIN;
            // Basar basmaz verilen puan etkinin değil, öncesinin puanıdır: etki 5. dakikada başlar, 15.'de tamdır.
            double begun = clamp((m - 5) / 10, 0, 1);
            if (e.session()) {
                long end = e.end > 0 ? e.end : e.start + (long) (usual[e.tag] * MIN);
                if (e.running(now)) end = Math.max(end, now);
                during = at < end ? begun : 0;
                after = at < end ? 0 : Math.exp(-(at - end) / (3.0 * HOUR));
            } else {
                double first = clamp((75 - m) / 30, 0, 1);
                during = first * begun;
                after = (1 - first) * Math.exp(-Math.max(0, m - 75) / 180);
            }
            int i = BASE + 2 * e.tag;
            f[i] = Math.min(1, f[i] + during);
            f[i + 1] = Math.min(1.5, f[i + 1] + after);
        }
    }

    static double[] usuals(List<Event> events) {
        double[] out = new double[TAGS];
        for (int i = 0; i < TAGS; i++) out[i] = usual(events, i);
        return out;
    }

    // ---------- öğrenme ----------

    static double target(int rating) {
        return 10 + 20 * (rating - 1);
    }

    static Weights learn(List<Rating> ratings, long now) {
        Weights out = new Weights();
        double[][] a = new double[K][K];
        double[] b = new double[K];
        for (int i = 0; i < K; i++) a[i][i] = 1 / (SPREAD[i] * SPREAD[i]);
        long before = 0;
        for (Rating r : ratings) {
            double w = Math.exp(-Math.max(0, now - r.at) / (double) DAY / FORGET_DAYS) / (NOISE * NOISE);
            // Arka arkaya verilen puanlar birbirine benzer: her biri tam puan kadar yeni bilgi taşımaz.
            w *= clamp((r.at - before) / (double) HOUR, 0.4, 1);
            before = r.at;
            double miss = target(r.value) - r.base - dot(PRIOR, r.f);
            for (int i = 0; i < K; i++) {
                b[i] += w * r.f[i] * miss;
                for (int j = 0; j < K; j++) a[i][j] += w * r.f[i] * r.f[j];
            }
            out.count++;
        }
        if (out.count == 0) return out;
        double[][] inv = invert(a);
        for (int i = 0; i < K; i++) {
            double delta = 0;
            for (int j = 0; j < K; j++) delta += inv[i][j] * b[j];
            out.mean[i] = PRIOR[i] + delta;
            out.sd[i] = Math.sqrt(Math.max(0, inv[i][i]));
        }
        return out;
    }

    static double dot(double[] a, double[] b) {
        double s = 0;
        for (int i = 0; i < a.length; i++) s += a[i] * b[i];
        return s;
    }

    /** Simetrik pozitif matrisin tersi (Gauss-Jordan). */
    private static double[][] invert(double[][] m) {
        int n = m.length;
        double[][] a = new double[n][2 * n];
        for (int i = 0; i < n; i++) {
            System.arraycopy(m[i], 0, a[i], 0, n);
            a[i][n + i] = 1;
        }
        for (int c = 0; c < n; c++) {
            int p = c;
            for (int r = c + 1; r < n; r++) if (Math.abs(a[r][c]) > Math.abs(a[p][c])) p = r;
            double[] t = a[c];
            a[c] = a[p];
            a[p] = t;
            double d = a[c][c];
            for (int j = 0; j < 2 * n; j++) a[c][j] /= d;
            for (int r = 0; r < n; r++) {
                if (r == c || a[r][c] == 0) continue;
                double k = a[r][c];
                for (int j = 0; j < 2 * n; j++) a[r][j] -= k * a[c][j];
            }
        }
        double[][] out = new double[n][n];
        for (int i = 0; i < n; i++) System.arraycopy(a[i], n, out[i], 0, n);
        return out;
    }

    // ---------- tahmin ----------

    private static final long STEP = 10 * MIN;

    /** Son puanla tahmin arasındaki fark birkaç saat eğriyi çeker: "şu an bitikim" dediğinde ekran da öyle görünsün. */
    private static double echo(Rating last, double missed, long at) {
        if (last == null || at < last.at) return 0;
        return 0.6 * missed * Math.exp(-(at - last.at) / (2.5 * HOUR));
    }

    /** Uçlarda yumuşar: eğri 0'a ya da 100'e yapışıp düz çizgi olmaz. */
    static double limit(double v) {
        if (v < 25) return 25 * Math.exp((v - 25) / 25);
        if (v > 85) return 100 - 15 * Math.exp(-(v - 85) / 15);
        return v;
    }

    static Forecast forecast(Inputs in) {
        Forecast o = new Forecast();
        Day d = day(in);
        double[] usual = usuals(in.events);
        for (Rating r : in.ratings) tags(in.events, usual, r.f, r.at, in.now);
        o.weights = learn(in.ratings, in.now);
        if (d == null) return o;
        o.ready = true;
        o.fresh = d.fresh;
        o.wake = d.wake;
        double[] w = o.weights.mean;

        Rating last = null;
        for (Rating r : in.ratings) if (r.at >= d.wake && r.at <= in.now && (last == null || r.at > last.at)) last = r;
        double missed = last == null ? 0 : target(last.value) - last.base - dot(w, last.f);
        if (last != null && in.now - last.at < CORRECTS) o.ratedNow = last.value;

        o.base = baseAt(in, d, in.now);
        o.f = features(in, d, in.now);
        o.now = limit(o.base + dot(w, o.f) + echo(last, missed, in.now));

        long nowHour = Math.floorDiv(in.now + in.offset, HOUR);
        long first = Math.floorDiv(d.wake + in.offset, HOUR);
        if (nowHour > first + BARS - 1) first = nowHour - BARS + 1;
        o.barStart = first * HOUR - in.offset;
        o.nowBar = (int) Math.max(0, nowHour - first);
        for (int i = 0; i < BARS; i++) {
            if (i == o.nowBar) {
                o.bars[i] = o.now;
                continue;
            }
            double sum = 0;
            int parts = 0;
            for (int m = 10; m < 60; m += 20) {
                long t = o.barStart + i * HOUR + m * MIN;
                if (t < d.wake + 20 * MIN && m < 50) continue; // uyanmadan önceki dakikalar o saatin ortalamasına girmez
                sum += value(in, d, w, last, missed, Math.max(t, d.wake + 20 * MIN));
                parts++;
            }
            o.bars[i] = sum / parts;
        }

        // Sıradaki dip ve zirve: uyanıştan 1,5 saat sonra ile 15,5 saat sonrası arasında.
        long from = Math.max(in.now, d.wake + HOUR * 3 / 2), to = d.wake + HOUR * 31 / 2;
        int n = (int) Math.max(0, (to - from) / STEP + 1);
        double[] v = new double[n];
        // Az önceki yürüyüşün, etiketin ya da puanın sönüşü dip sayılmaz: dönüşler günün kendi eğrisinde aranır.
        for (int i = 0; i < n; i++) v[i] = steady(in, d, w, from + i * STEP);
        for (int i = 1; i < n - 1 && (o.dip < 0 || o.peak < 0); i++) {
            int kind = turn(v, i);
            if (kind < 0 && o.dip < 0) {
                o.dip = from + i * STEP;
                o.dipValue = value(in, d, w, last, missed, o.dip);
            }
            if (kind > 0 && o.peak < 0) {
                o.peak = from + i * STEP;
                o.peakValue = value(in, d, w, last, missed, o.peak);
            }
        }

        int[] shown = {DEBT, SHORT, HRV, RHR, STRAIN, STEPS, MOVE, LIGHT, TEMP, PRESSURE};
        for (int i : shown) {
            double p = w[i] * o.f[i];
            if (Math.abs(p) >= 1) o.reasons.add(new Reason(i, p));
        }
        for (int i = BASE; i < K; i++) {
            double p = w[i] * o.f[i];
            if (Math.abs(p) >= 1) o.reasons.add(new Reason(i, p));
        }
        o.reasons.sort((x, y) -> Double.compare(Math.abs(y.points), Math.abs(x.points)));
        return o;
    }

    private static double value(Inputs in, Day d, double[] w, Rating last, double missed, long at) {
        return limit(baseAt(in, d, at) + dot(w, features(in, d, at)) + echo(last, missed, at));
    }

    private static double steady(Inputs in, Day d, double[] w, long at) {
        double[] f = features(in, d, at);
        f[MOVE] = 0;
        for (int i = BASE; i < K; i++) f[i] = 0;
        return baseAt(in, d, at) + dot(w, f);
    }

    /** +1: iki yanı en az 1,5 puan alçalan tepe. -1: iki yanı yükselen çukur. 0: hiçbiri. */
    private static int turn(double[] v, int at) {
        for (int sign = 1; sign >= -1; sign -= 2) {
            if (sign * (v[at] - v[at - 1]) <= 0 || sign * (v[at] - v[at + 1]) < 0) continue;
            if (falls(v, at, -1, sign) && falls(v, at, 1, sign)) return sign;
        }
        return 0;
    }

    private static boolean falls(double[] v, int at, int step, int sign) {
        for (int i = at + step; i >= 0 && i < v.length; i += step) {
            double gap = sign * (v[at] - v[i]);
            if (gap < 0) return false;
            if (gap >= 1.5) return true;
        }
        // Pencerenin sol kenarı şu an demek: yükselişin ortasındaysak zirve yine zirvedir.
        return step < 0;
    }
}
