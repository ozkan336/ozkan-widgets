package com.ozkan.widgets.battery;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Beden pili, saf Java (Android yok). Son günler 15 dakikalık dilimlerle baştan oynatılır: uyku doldurur, nabız ve hareket boşaltır.
 * Her ölçü Özkan'ın kendi ortalamasına göredir. Sayının kendisi tıbbi bir ölçüm değildir.
 */
final class BatteryModel {
    private BatteryModel() {}

    static final long MIN = 60_000L, HOUR = 60 * MIN, DAY = 24 * HOUR, SLOT = 15 * MIN;
    static final int WATCH = 0, BAND = 1; // Huawei (Gadgetbridge ya da Health Sync), Fitbit (Google Health)
    static final int NORMAL = 0, SLEEP = 1, SPORT = 2, MOVE = 3, TENSE = 4, REST = 5, GUESS = 6;
    static final int BARS = 24, PER_BAR = 4;
    static final double LOW = 5, HIGH = 100;

    private static final int REPLAY_DAYS = 9;
    /** İhtiyaç kadar, sıradan kalitede bir uykunun doldurduğu ve sıradan bir günün boşalttığı. */
    private static final double FULL_NIGHT = 78, TYPICAL_DAY = 62;
    /** 25 yaş için kaba en yüksek nabız. */
    private static final double TOP_PULSE = 195;
    private static final int STEPS_STILL = 100, STEPS_MOVE = 300;
    /** Bir düzeltme eğriyi bu kadar kaydırır, dolma ya da boşalma hızını da kalıcı olarak bu oranda. */
    static final double FIX = 8, LEARN = 0.05;

    static final class Sleep {
        final long start, end;
        final int asleep, deep; // dakika: uyunan; derin + REM

        Sleep(long start, long end, int asleep, int deep) {
            this.start = start;
            this.end = end;
            this.asleep = asleep;
            this.deep = deep;
        }

        boolean main() {
            return asleep >= 120;
        }
    }

    static final class Slot {
        final int bpm, source, steps; // bpm 0: ölçüm yok

        Slot(int bpm, int source, int steps) {
            this.bpm = bpm;
            this.source = source;
            this.steps = steps;
        }
    }

    static final class Inputs {
        long now;
        int offset, need = 480;
        List<Sleep> sleeps = new ArrayList<>();
        TreeMap<Long, Slot> slots = new TreeMap<>();
        /** Kalkılan güne göre gece ln(RMSSD) ve dinlenik nabız, kaynak başına. */
        final List<TreeMap<Long, Double>> hrv = Arrays.asList(new TreeMap<>(), new TreeMap<>()), rhr = Arrays.asList(new TreeMap<>(), new TreeMap<>());
        /** Uyanıkken ölçülen ln(RMSSD), dilim başına. Sadece Huawei. */
        TreeMap<Long, Double> dayHrv = new TreeMap<>();
        /** Düzeltme anı ve yönü: +1 "daha doluyum", -1 "daha boşum". */
        TreeMap<Long, Integer> fixes = new TreeMap<>();
    }

    static final class Forecast {
        boolean ready, fresh; // fresh: dün gecenin uykusu geldi
        double now, change;   // change: son 45 dakikadaki değişim
        long barStart, woke, lastPulse;
        final double[] bars = new double[BARS];
        final int[] kinds = new int[BARS];
        double morning, sport, move, tense, rest; // bugün: sabahki pil, neyin ne yediği
        double[] curve = new double[0];            // barStart'tan beri dilim sonu değerleri
        int[] curveKinds = new int[0];
        double quality = 1;                        // dün gecenin toparlama çarpanı
        int dayHrvDays;
    }

    // ---------- istatistik ----------

    static double median(List<Double> v) {
        if (v.isEmpty()) return Double.NaN;
        List<Double> s = new ArrayList<>(v);
        Collections.sort(s);
        int n = s.size();
        return n % 2 == 1 ? s.get(n / 2) : (s.get(n / 2 - 1) + s.get(n / 2)) / 2;
    }

    /** Kendi ortalamasından kaç standart sapma uzakta; en az atLeast örnek yoksa 0. */
    static double z(double value, List<Double> others, int atLeast, double leastSpread) {
        if (others.size() < atLeast) return 0;
        double sum = 0, sq = 0;
        for (double o : others) sum += o;
        double mean = sum / others.size();
        for (double o : others) sq += (o - mean) * (o - mean);
        double sd = Math.max(leastSpread, Math.sqrt(sq / others.size()));
        return clamp((value - mean) / sd, -2, 2);
    }

    static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static long day(long at, int offset) {
        return Math.floorDiv(at + offset, DAY);
    }

    /** Uyku kalkılan güne yazılır; akşam 20'den sonra biten ertesi güne. */
    static long wakeDay(long end, int offset) {
        return day(end + 4 * HOUR, offset);
    }

    private static int part(long at, int offset) {
        long h = Math.floorMod(at + offset, DAY) / HOUR;
        return h >= 5 && h < 12 ? 0 : h >= 12 && h < 18 ? 1 : 2;
    }

    // ---------- hesap ----------

    static Forecast forecast(Inputs in) {
        return new Run(in).go();
    }

    private static final class Run {
        final Inputs in;
        final Forecast f = new Forecast();
        final double[] resting = new double[2];
        final double[][] usual = new double[2][3];
        final List<List<Double>> dayParts = Arrays.asList(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        final List<Double> dayAll = new ArrayList<>();
        final List<Sleep> nights = new ArrayList<>();
        final long first, last;
        double dayWeight, gain = 1, drain = 1;

        Run(Inputs in) {
            this.in = in;
            last = Math.floorDiv(in.now, SLOT);
            first = last - REPLAY_DAYS * DAY / SLOT;
        }

        Forecast go() {
            if (!sleeps()) return f;
            f.ready = true;
            baselines();
            learn();
            normalize();
            replay();
            return f;
        }

        /** Verisi olmayan geceye her zamanki uyku konur: yoksa pil boş yere dibe vurur. */
        private boolean sleeps() {
            List<Double> beds = new ArrayList<>(), wakes = new ArrayList<>(), spans = new ArrayList<>(), deeps = new ArrayList<>();
            Set<Long> have = new HashSet<>();
            for (Sleep s : in.sleeps) {
                if (s.end <= s.start) continue;
                nights.add(s);
                if (!s.main()) continue;
                long d = wakeDay(s.end, in.offset), midnight = d * DAY - in.offset;
                have.add(d);
                beds.add((double) (s.start - midnight));
                wakes.add((double) (s.end - midnight));
                spans.add((double) s.asleep);
                deeps.add((double) s.deep);
            }
            if (have.isEmpty()) return false;
            long today = day(in.now, in.offset);
            f.fresh = have.contains(today);
            long bed = (long) median(beds), wake = (long) median(wakes);
            for (long d = today - REPLAY_DAYS; d <= today; d++) {
                long midnight = d * DAY - in.offset;
                if (have.contains(d) || d == today && in.now < midnight + wake + 30 * MIN) continue;
                Sleep guess = new Sleep(midnight + bed, midnight + wake, (int) median(spans), (int) median(deeps));
                boolean clash = false;
                for (Sleep s : nights) clash |= s.start < guess.end && guess.start < s.end;
                if (!clash && guess.end > guess.start) nights.add(guess);
            }
            nights.sort((a, b) -> Long.compare(a.start, b.start));
            return true;
        }

        /** Dilimin ne kadarı uykuda. */
        private double asleep(long slot) {
            long from = slot * SLOT, to = from + SLOT, sum = 0;
            for (Sleep s : nights) sum += Math.max(0, Math.min(to, s.end) - Math.max(from, s.start));
            return Math.min(1, sum / (double) SLOT);
        }

        private int steps(long slot) {
            Slot s = in.slots.get(slot);
            return s == null ? 0 : s.steps;
        }

        private double effort(Slot s) {
            return clamp((s.bpm - resting[s.source]) / (TOP_PULSE - resting[s.source]), 0, 1);
        }

        private boolean sport(long slot) {
            Slot s = in.slots.get(slot);
            return s != null && s.bpm > 0 && effort(s) >= 0.38;
        }

        /** Hareketsiz: bu ve önceki dilimde adım yok denecek kadar az, son bir saatte spor yok. */
        private boolean still(long slot) {
            if (steps(slot) >= STEPS_STILL || steps(slot - 1) >= STEPS_STILL) return false;
            for (int i = 0; i <= 4; i++) if (sport(slot - i)) return false;
            return true;
        }

        private void baselines() {
            for (int src = 0; src < 2; src++) {
                double r = median(new ArrayList<>(in.rhr.get(src).values()));
                if (Double.isNaN(r)) {
                    List<Double> all = new ArrayList<>();
                    for (Slot s : in.slots.values()) if (s.bpm > 0 && s.source == src) all.add((double) s.bpm);
                    Collections.sort(all);
                    r = all.isEmpty() ? 60 : all.get(all.size() / 20);
                }
                resting[src] = r;
            }
            for (int src = 0; src < 2; src++) {
                List<List<Double>> parts = Arrays.asList(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
                List<Double> all = new ArrayList<>();
                for (Map.Entry<Long, Slot> e : in.slots.entrySet()) {
                    Slot s = e.getValue();
                    if (s.bpm <= 0 || s.source != src || asleep(e.getKey()) > 0 || !still(e.getKey())) continue;
                    parts.get(part(e.getKey() * SLOT, in.offset)).add((double) s.bpm);
                    all.add((double) s.bpm);
                }
                double whole = all.size() >= 12 ? median(all) : resting[src] + 14;
                for (int p = 0; p < 3; p++) usual[src][p] = parts.get(p).size() >= 12 ? median(parts.get(p)) : whole;
            }
            Set<Long> days = new HashSet<>();
            for (Map.Entry<Long, Double> e : in.dayHrv.entrySet()) {
                if (asleep(e.getKey()) > 0 || !still(e.getKey())) continue;
                long at = e.getKey() * SLOT;
                dayParts.get(part(at, in.offset)).add(e.getValue());
                dayAll.add(e.getValue());
                days.add(day(at, in.offset));
            }
            // İki hafta birikene kadar gündüz HRV'si pile az karışır.
            f.dayHrvDays = days.size();
            dayWeight = days.size() >= 14 ? 1 : 0.4;
        }

        /** Düzeltmeler kalkıştan sonraki 3 saatteyse dolma, sonrasıysa boşalma hızını öğretir. */
        private void learn() {
            double up = 0, down = 0;
            for (Map.Entry<Long, Integer> e : in.fixes.entrySet()) {
                boolean morning = false;
                for (Sleep s : nights) morning |= s.main() && e.getKey() >= s.end && e.getKey() - s.end < 3 * HOUR;
                if (morning) up += e.getValue();
                else down += e.getValue();
            }
            gain = clamp(Math.exp(LEARN * up), 0.6, 1.5);
            drain = clamp(Math.exp(-LEARN * down), 0.6, 1.6);
        }

        /** Saat başına boşalma; eksi ise hafif dolma. kind[0]'a dilimin türünü yazar. */
        private double rate(long slot, int[] kind) {
            Slot s = in.slots.get(slot);
            if (s == null || s.bpm <= 0) {
                kind[0] = steps(slot) >= STEPS_MOVE ? MOVE : GUESS;
                return kind[0] == MOVE ? 5.5 : 3.6;
            }
            double x = effort(s), r = 1.7 + 11 * x + 24 * x * x;
            if (x >= 0.38) {
                kind[0] = SPORT;
                return r;
            }
            if (!still(slot)) {
                kind[0] = s.steps >= STEPS_MOVE ? MOVE : NORMAL;
                return r;
            }
            long at = slot * SLOT;
            double over = s.bpm - usual[s.source][part(at, in.offset)], hrv = 0;
            Double v = in.dayHrv.get(slot);
            if (v == null) v = in.dayHrv.get(slot - 1);
            if (v != null) {
                List<Double> same = dayParts.get(part(at, in.offset));
                hrv = z(v, same.size() >= 8 ? same : dayAll, 8, 0.12);
            }
            kind[0] = NORMAL;
            if (over >= 6) {
                r += Math.min(4, (over - 6) / 5 + 0.5);
                if (hrv < -0.5) r += -hrv * dayWeight; // HRV iyiyse çelişki var: sadece nabza bakılır
                if (over >= 10) kind[0] = TENSE;
            } else if (s.bpm <= resting[s.source] + 8) {
                kind[0] = REST;
                r = 0.4 - Math.max(0, hrv) * 0.8 * dayWeight;
            } else if (over <= 0 && hrv > 0) {
                r -= hrv * 0.8 * dayWeight;
            }
            return r;
        }

        /** Sıradan bir gününün toplam boşalması TYPICAL_DAY olsun: nabzı genelde yüksek ya da düşük ölçülen biri uçlarda yaşamasın. */
        private void normalize() {
            TreeMap<Long, double[]> days = new TreeMap<>();
            for (long s = first; s < last; s++) {
                double up = 1 - asleep(s);
                if (up <= 0) continue;
                int[] kind = new int[1];
                double r = rate(s, kind);
                double[] d = days.computeIfAbsent(day(s * SLOT, in.offset), k -> new double[3]);
                d[0] += r * up / PER_BAR;
                d[1] += up;
                if (kind[0] != GUESS) d[2] += up;
            }
            long today = day(in.now, in.offset);
            List<Double> full = new ArrayList<>();
            for (Map.Entry<Long, double[]> e : days.entrySet()) {
                double[] d = e.getValue();
                if (e.getKey() < today && d[1] >= 40 && d[2] / d[1] >= 0.6) full.add(d[0]);
            }
            if (full.size() >= 4) drain *= clamp(TYPICAL_DAY / median(full), 0.7, 1.4);
        }

        private List<Double> without(TreeMap<Long, Double> all, long day) {
            List<Double> out = new ArrayList<>();
            for (Map.Entry<Long, Double> e : all.entrySet()) if (e.getKey() != day) out.add(e.getValue());
            return out;
        }

        /** Gece ne kadar toparladı: HRV, dinlenik nabız ve derin+REM payı, her biri aynı cihazın kendi ortalamasına göre. */
        private double quality(Sleep n) {
            if (!n.main()) return 1;
            long d = wakeDay(n.end, in.offset);
            double q = 1;
            for (int src = 0; src < 2; src++) {
                Double v = in.hrv.get(src).get(d);
                if (v == null) continue;
                q += 0.08 * z(v, without(in.hrv.get(src), d), 5, 0.08);
                break; // Huawei varsa Fitbit'e bakılmaz
            }
            for (int src = 0; src < 2; src++) {
                Double v = in.rhr.get(src).get(d);
                if (v == null) continue;
                q -= 0.05 * z(v, without(in.rhr.get(src), d), 5, 1.5);
                break;
            }
            if (n.deep > 0) {
                List<Double> shares = new ArrayList<>();
                for (Sleep o : in.sleeps) if (o != n && o.main() && o.deep > 0) shares.add(o.deep / (double) o.asleep);
                q += 0.03 * z(n.deep / (double) n.asleep, shares, 5, 0.03);
            }
            return clamp(q, 0.7, 1.15);
        }

        private void replay() {
            double[] perSlot = new double[nights.size()];
            Sleep night = null;
            for (int i = 0; i < perSlot.length; i++) {
                Sleep n = nights.get(i);
                double q = quality(n);
                perSlot[i] = FULL_NIGHT * Math.min(1.15, n.asleep / (double) in.need) * q * gain * SLOT / (n.end - n.start);
                if (n.main() && n.end <= in.now) {
                    night = n;
                    f.quality = q;
                }
            }
            f.woke = night == null ? in.now : night.end;
            int len = (int) (last - first + 1);
            double[] value = new double[len];
            int[] kinds = new int[len];
            double b = 55;
            boolean up = false;
            for (int i = 0; i < len; i++) {
                long slot = first + i, from = slot * SLOT, to = Math.min(from + SLOT, in.now);
                double share = (to - from) / (double) SLOT, before = b, sleeping = 0;
                for (int k = 0; k < perSlot.length; k++) {
                    Sleep n = nights.get(k);
                    double o = Math.max(0, Math.min(to, n.end) - Math.max(from, n.start)) / (double) SLOT;
                    sleeping += o;
                    b += perSlot[k] * o * clamp((106 - b) / 26, 0, 1); // 80'den sonra yavaş dolar: 100 ancak gerçekten iyi gecede
                }
                double awake = Math.max(0, share - sleeping);
                int[] kind = {SLEEP};
                double used = 0;
                if (awake > 0) {
                    used = rate(slot, kind) / PER_BAR * awake * drain;
                    b -= used;
                }
                if (sleeping > awake) kind[0] = SLEEP;
                b = clamp(b, LOW, HIGH);
                for (int fix : in.fixes.subMap(from, from + SLOT).values()) b = clamp(b + fix * FIX, LOW, HIGH);
                value[i] = b;
                kinds[i] = kind[0];
                if (!up && to >= f.woke) {
                    up = true;
                    f.morning = before > b ? before : b;
                } else if (up && used > 0) {
                    if (kind[0] == SPORT) f.sport += used;
                    else if (kind[0] == MOVE) f.move += used;
                    else if (kind[0] == TENSE) f.tense += used;
                    else f.rest += used;
                }
            }
            f.now = b;
            f.change = b - value[Math.max(0, len - 4)];
            for (Map.Entry<Long, Slot> e : in.slots.descendingMap().entrySet()) {
                if (e.getValue().bpm <= 0) continue;
                f.lastPulse = Math.min(in.now, (e.getKey() + 1) * SLOT);
                break;
            }
            // Grafik: saat başlarına oturan 24 çubuk, sonuncusu içinde olunan saat.
            long localHour = Math.floorDiv(in.now + in.offset, HOUR);
            f.barStart = (localHour - BARS + 1) * HOUR - in.offset;
            int at = (int) (f.barStart / SLOT - first);
            f.curve = Arrays.copyOfRange(value, at, len);
            f.curveKinds = Arrays.copyOfRange(kinds, at, len);
            for (int i = 0; i < BARS; i++) {
                int[] n = new int[7];
                int end = Math.min(f.curve.length, (i + 1) * PER_BAR);
                for (int k = i * PER_BAR; k < end; k++) n[f.curveKinds[k]]++;
                f.bars[i] = f.curve[end - 1];
                f.kinds[i] = n[SPORT] > 0 ? SPORT : n[SLEEP] >= 2 ? SLEEP : n[TENSE] >= 2 ? TENSE : n[GUESS] >= 3 ? GUESS : NORMAL;
            }
        }
    }
}
