package com.ozkan.widgets.why;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * "Neden yorgunum?" motoru. Android'e dokunmaz, düz Java ile test edilir.
 *
 * Akinator gibi çalışır: telefonun bildikleri her sebebe bir başlangıç ihtimali verir, her kart ihtimalleri
 * değiştirir (Bayes), sıradaki soru belirsizliği en çok azaltan olandır. Sebebi kanıtlamaz, "olabilir" der.
 * Saat bilgisi ve nabız/HRV bu yarışa bilerek girmez: yüksek nabız tek başına sebep göstermiyor.
 */
final class WhyModel {
    private WhyModel() {}

    static final long MIN = 60_000L, HOUR = 3_600_000L, DAY = 86_400_000L;
    static final int LEFT = 0, RIGHT = 1, NONE = 2;
    /** En az ve en çok kart; bir sebep ENOUGH'a varınca durur. */
    static final int LEAST = 2, MOST = 5;
    static final double ENOUGH = 0.45;
    /** Bunun altında kalan en iyi sebep bile "net değil" sayılır. */
    static final double UNSURE = 0.22;
    /** Motor kendi tablosuna tam güvenmez: bu kadarı rastgele cevap payı. */
    private static final double DOUBT = 0.15;

    static final int C = WhyTables.CAUSE.length, Q = WhyTables.QUESTION.length, S = WhyTables.SIGN.length;

    static int cause(String key) {
        return Arrays.asList(WhyTables.CAUSE).indexOf(key);
    }

    static int question(String key) {
        return Arrays.asList(WhyTables.QUESTION).indexOf(key);
    }

    static int sign(String key) {
        return Arrays.asList(WhyTables.SIGN).indexOf(key);
    }

    // ---------- telefonun bildikleri ----------

    static final class Night {
        final int asleep, wake, awake; // dakika: uyunan, kalkış saati, yatakta uyanık

        Night(int asleep, int wake, int awake) {
            this.asleep = asleep;
            this.wake = wake;
            this.awake = awake;
        }
    }

    static final class Inputs {
        long now;
        /** Yerel saat farkı, ms. */
        long offset;
        int need = 480;
        /** Bu dokunuşta ölçülen ışık, lux; -1: ölçülmedi. */
        double lux = -1;
        TreeMap<Long, Night> nights = new TreeMap<>();      // kalkılan gün -> gece
        TreeMap<Long, double[]> hours = new TreeMap<>();    // UTC saat numarası -> {ortalama nabız (0: yok), adım}
        TreeMap<Long, Double> hrv = new TreeMap<>();        // gün -> gece ln(RMSSD)
        TreeMap<Long, Double> dayHrv = new TreeMap<>();     // UTC saat numarası -> hareketsizken ln(RMSSD)
        TreeMap<Long, Double> rhr = new TreeMap<>();        // gün -> dinlenik nabız
        TreeMap<Long, double[]> weather = new TreeMap<>();  // UTC saat numarası -> {hissedilen, basınç, ışınım}
        TreeMap<Long, Boolean> screen = new TreeMap<>();    // dakika -> ekran açık mıydı
    }

    /** Ham verinin söylediği. Bilinmeyen hiçbir şey "hayır" sayılmaz: Boolean null, sayı -1 kalır. */
    static final class Facts {
        long now;
        int hour;
        Night night;               // bugün kalkılan gece; verisi gelmediyse null
        int usualSleep = -1;
        double awake = -1;         // uyanalı kaç saat
        int recentSteps = -1, todaySteps = -1;
        double feels = Double.NaN, lux = -1;
        int screenOn = -1;         // son 2 saatteki açık yoklama sayısı
        boolean daylight;          // dışarısı şu an aydınlık
        boolean justWoke, bedtime, dip;
        int rhrUp;                 // dinlenik nabız her zamankinden kaç yüksek; sıradansa 0
        boolean hrvLow, dayHrvLow;
        int pulseUp;               // otururken nabız her zamankinden kaç yüksek; sıradansa 0
        final Boolean[] sign = new Boolean[S];
    }

    static double median(List<Double> v) {
        if (v.isEmpty()) return Double.NaN;
        List<Double> s = new ArrayList<>(v);
        Collections.sort(s);
        int n = s.size();
        return n % 2 == 1 ? s.get(n / 2) : (s.get(n / 2 - 1) + s.get(n / 2)) / 2;
    }

    /** {ortalama, standart sapma, sayı} */
    private static double[] stats(Iterable<Double> values) {
        double sum = 0, sq = 0;
        int n = 0;
        for (double v : values) {
            sum += v;
            sq += v * v;
            n++;
        }
        double mean = n == 0 ? 0 : sum / n;
        return new double[] {mean, n == 0 ? 0 : Math.sqrt(Math.max(0, sq / n - mean * mean)), n};
    }

    static long localDay(Inputs in, long at) {
        return Math.floorDiv(at + in.offset, DAY);
    }

    static Facts facts(Inputs in) {
        Facts f = new Facts();
        f.now = in.now;
        long today = localDay(in, in.now), hour = Math.floorDiv(in.now, HOUR);
        double clock = Math.floorMod(in.now + in.offset, DAY) / (double) HOUR;
        f.hour = (int) clock;
        f.lux = in.lux;
        sleep(in, f, today, clock);
        moves(in, f, hour, today);
        outside(in, f, hour);
        body(in, f, today, hour);

        int on = 0, all = 0;
        for (boolean b : in.screen.tailMap(in.now / MIN - 120).values()) {
            all++;
            if (b) on++;
        }
        f.screenOn = all == 0 ? -1 : on;
        // Ekran kapalıyken telefon uyur ve yoklama seyrekleşir: az yoklama "hep açıktı" demek değil.
        if (on >= 5) f.sign[sign("ekran_acik")] = true;
        else if (all >= 4 && on <= 2) f.sign[sign("ekran_acik")] = false;
        return f;
    }

    private static void sleep(Inputs in, Facts f, long today, double clock) {
        List<Double> slept = new ArrayList<>(), wakes = new ArrayList<>(), restless = new ArrayList<>();
        for (Night n : in.nights.subMap(today - 14, today).values()) {
            slept.add((double) n.asleep);
            wakes.add((double) n.wake);
            restless.add((double) n.awake);
        }
        if (slept.size() >= 4) f.usualSleep = (int) Math.round(median(slept));
        Night n = in.nights.get(today);
        boolean before = n == null && clock < 5 && in.nights.containsKey(today - 1); // gece yarısından sonra hâlâ ayakta
        if (n != null && today * DAY + n.wake * MIN - in.offset > in.now) n = null;
        if (n != null) f.night = n;
        else if (before) f.night = in.nights.get(today - 1);
        if (f.night != null) {
            f.awake = (in.now + in.offset - (before ? today - 1 : today) * DAY - f.night.wake * MIN) / (double) HOUR;
            int bar = f.usualSleep < 0 ? in.need : Math.min(in.need, f.usualSleep);
            f.sign[sign("uyku_kisa")] = f.night.asleep <= Math.max(300, bar - 45);
            double usual = restless.size() >= 4 ? median(restless) : 45;
            f.sign[sign("gece_uyanik")] = f.night.awake >= Math.max(60, usual + 25);
        }
        f.justWoke = f.awake >= 0 && f.awake < 0.75;
        f.bedtime = f.awake >= 16;
        if (wakes.size() >= 4) {
            double since = clock - median(wakes) / 60;
            f.dip = since >= 5 && since <= 7.5;
        }
    }

    private static void moves(Inputs in, Facts f, long hour, long today) {
        // Bileklik geç eşitlenir ya da takılı değildir: son iki saatte hiç kayıt yoksa adım bilinmiyor.
        boolean fresh = false;
        for (double[] h : in.hours.subMap(hour - 1, true, hour, true).values()) fresh |= h[0] > 0 || h[1] > 0;
        if (!fresh) return;
        double recent = 0, day = 0;
        for (double[] h : in.hours.subMap(hour - 2, true, hour, true).values()) recent += h[1];
        long midnight = Math.floorDiv(today * DAY - in.offset, HOUR);
        for (double[] h : in.hours.subMap(midnight, true, hour, true).values()) day += h[1];
        f.recentSteps = (int) recent;
        f.todaySteps = (int) day;
        // Saatler tam saat başı: içinde bulunulan saatle birlikte 2-3 saat eder.
        f.sign[sign("az_adim")] = recent < 350;
        f.sign[sign("cok_hareket")] = recent >= 4000 || day >= 11000;
    }

    private static void outside(Inputs in, Facts f, long hour) {
        double[] w = in.weather.get(hour);
        if (w != null) {
            f.feels = w[0];
            f.daylight = w[2] >= 20;
            f.sign[sign("disari_soguk")] = w[0] < 10;
        }
        // Gece loş ışık normaldir, sebep sayılmaz.
        if (f.lux >= 0 && f.daylight) f.sign[sign("oda_los")] = f.lux < 100;
    }

    /** Beden ölçümleri sebep yarışına girmez, yalnızca not düşürür. */
    private static void body(Inputs in, Facts f, long today, long hour) {
        Double rhr = in.rhr.get(today), hrv = in.hrv.get(today);
        double[] usual = stats(in.rhr.subMap(today - 30, today).values());
        if (rhr != null && usual[2] >= 7 && rhr - usual[0] >= Math.max(4, 1.5 * usual[1])) f.rhrUp = (int) Math.round(rhr - usual[0]);
        usual = stats(in.hrv.subMap(today - 30, today).values());
        f.hrvLow = hrv != null && usual[2] >= 7 && usual[0] - hrv >= Math.max(0.15, 1.5 * usual[1]);

        // Gündüz HRV'si geceyle değil, günün aynı bölümündeki kendi ortalamasıyla kıyaslanır; tek ölçüme güvenilmez.
        List<Double> last = new ArrayList<>(), same = new ArrayList<>();
        int part = f.hour / 6;
        for (Map.Entry<Long, Double> e : in.dayHrv.entrySet()) {
            if (e.getKey() > hour) continue;
            if (hour - e.getKey() <= 3) last.add(e.getValue());
            else if (hour - e.getKey() > 12 && Math.floorMod(e.getKey() + in.offset / HOUR, 24) / 6 == part) same.add(e.getValue());
        }
        usual = stats(same);
        f.dayHrvLow = last.size() >= 2 && usual[2] >= 10 && usual[0] - median(last) >= Math.max(0.2, 1.5 * usual[1]);

        List<Double> still = new ArrayList<>();
        for (Map.Entry<Long, double[]> e : in.hours.headMap(hour - 1).entrySet()) {
            long clock = Math.floorMod(e.getKey() + in.offset / HOUR, 24);
            if (clock >= 10 && clock <= 23 && e.getValue()[0] > 0 && e.getValue()[1] < 300) still.add(e.getValue()[0]);
        }
        double[] h = in.hours.get(hour), p = in.hours.get(hour - 1);
        if (still.size() >= 20 && h != null && p != null && h[0] > 0 && p[0] > 0 && h[1] < 200 && p[1] < 200) {
            double up = Math.min(h[0], p[0]) - median(still);
            if (up >= 12) f.pulseUp = (int) Math.round(up);
        }
    }

    // ---------- kişiye özel ----------

    /** Özkan'ın kendi yazdığı sebep. Olasılıkları onu her seçişindeki cevaplardan oluşur. */
    static final class Own {
        final String key, name, help;

        Own(String key, String name, String help) {
            this.key = key;
            this.name = name;
            this.help = help;
        }
    }

    /** Bir yorgunluk ya da iyilik kaydı. */
    static final class Log {
        long at;
        boolean tired;
        /** Cevaplar: soru -> LEFT, RIGHT, NONE; -1: sorulmadı. */
        int[] answer = blank();
        String cause = "", second = "", action = "";
        /** Özkan'ın "asıl sebep buydu" dediği; boşsa demedi. */
        String truth = "";
        /** 0: sorulmadı, 1: iyi geldi, 2: değişmedi, 3: denemedi. */
        int outcome;
        String good = "";
    }

    static int[] blank() {
        int[] a = new int[Q];
        Arrays.fill(a, -1);
        return a;
    }

    static final class Personal {
        List<Own> own = new ArrayList<>();
        List<Log> logs = new ArrayList<>();
    }

    /** Hazır sebepler + kendi yazdıkları. */
    static String keyOf(Personal me, int i) {
        return i < C ? WhyTables.CAUSE[i] : me.own.get(i - C).key;
    }

    static int indexOf(Personal me, String key) {
        int i = cause(key);
        if (i >= 0) return i;
        for (int k = 0; k < me.own.size(); k++) if (me.own.get(k).key.equals(key)) return C + k;
        return -1;
    }

    static String name(Personal me, int i) {
        return i < C ? WhyTables.NAME[i] : me.own.get(i - C).name;
    }

    /** Motorun kullandığı tablo: hazır olasılıklar, Özkan'ın düzeltmeleriyle kaydırılmış. */
    static final class Table {
        final int n;
        final double[] weight;
        final double[][][] answer;
        final double[][] seen;

        Table(Personal me) {
            n = C + me.own.size();
            weight = new double[n];
            answer = new double[n][Q][3];
            seen = new double[n][];
            int[] told = new int[n];
            double[][][] count = new double[n][Q][3];
            for (Log l : me.logs) {
                int i = l.tired && !l.truth.isEmpty() ? indexOf(me, l.truth) : -1;
                if (i < 0) continue;
                told[i]++;
                for (int q = 0; q < Q; q++) if (l.answer[q] >= 0) count[i][q][l.answer[q]]++;
            }
            for (int i = 0; i < n; i++) {
                boolean ready = i < C;
                // Sadece kendi ağzıyla söylediği sebep ağırlığı artırır; önerinin iyi gelmesi teşhisi kanıtlamaz.
                weight[i] = (ready ? WhyTables.WEIGHT[i] : 4) + Math.min(15, 1.5 * told[i]);
                seen[i] = ready ? WhyTables.SEEN[i] : WhyTables.SIGN_USUAL;
                double trust = ready ? 8 : 3;
                for (int q = 0; q < Q; q++) {
                    double[] start = ready ? WhyTables.ANSWER[i][q] : WhyTables.USUAL[q];
                    double sum = 0;
                    for (int a = 0; a < 3; a++) sum += answer[i][q][a] = start[a] * trust + count[i][q][a];
                    for (int a = 0; a < 3; a++) answer[i][q][a] = (1 - DOUBT) * answer[i][q][a] / sum + DOUBT / 3;
                }
            }
        }
    }

    // ---------- motor ----------

    /** Aynı şeyi soran kartla işaret: {soru, işaret, işaretin desteklediği kart}. */
    private static final int[][] SAME = {{question("uyku"), sign("uyku_kisa"), LEFT}, {question("uyku"), sign("gece_uyanik"), RIGHT}, {question("hareket"), sign("az_adim"), LEFT},
        {question("hareket"), sign("cok_hareket"), RIGHT}, {question("yer"), sign("oda_los"), RIGHT}, {question("ugras"), sign("ekran_acik"), LEFT}};

    /** Kart telefonla çelişiyorsa kart geçerlidir, işaret hesaptan düşer. */
    static boolean overruled(int sign, boolean seen, int[] answer) {
        for (int[] s : SAME) if (s[1] == sign && answer[s[0]] >= 0 && seen != (answer[s[0]] == s[2])) return true;
        return false;
    }

    static double[] chances(Table t, Facts f, int[] answer) {
        double[] p = t.weight.clone();
        for (int s = 0; s < S; s++) {
            Boolean seen = f.sign[s];
            if (seen == null || overruled(s, seen, answer)) continue;
            for (int i = 0; i < t.n; i++) {
                double q = (1 - DOUBT) * t.seen[i][s] + DOUBT / 2;
                p[i] *= seen ? q : 1 - q;
            }
        }
        for (int q = 0; q < Q; q++) if (answer[q] >= 0) for (int i = 0; i < t.n; i++) p[i] *= t.answer[i][q][answer[q]];
        double sum = 0;
        for (double v : p) sum += v;
        for (int i = 0; i < p.length; i++) p[i] /= sum;
        return p;
    }

    static int asked(int[] answer) {
        int n = 0;
        for (int a : answer) if (a >= 0) n++;
        return n;
    }

    /** Sıradaki soru; yeterince belli olduysa ya da kart hakkı bittiyse -1. */
    static int next(Table t, Facts f, int[] answer) {
        int asked = asked(answer);
        if (asked >= MOST) return -1;
        double[] p = chances(t, f, answer);
        double top = 0;
        for (double v : p) top = Math.max(top, v);
        if (asked >= LEAST && top >= ENOUGH) return -1;
        int best = -1;
        double least = Double.MAX_VALUE;
        for (int q = 0; q < Q; q++) {
            if (answer[q] >= 0) continue;
            double left = 0; // cevaptan sonra beklenen belirsizlik
            for (int a = 0; a < 3; a++) {
                double sum = 0, h = 0;
                for (int i = 0; i < t.n; i++) sum += p[i] * t.answer[i][q][a];
                for (int i = 0; i < t.n; i++) {
                    double v = p[i] * t.answer[i][q][a] / sum;
                    if (v > 0) h -= v * Math.log(v);
                }
                left += sum * h;
            }
            if (left < least - 1e-12) {
                least = left;
                best = q;
            }
        }
        return best;
    }

    /** En olası iki sebep. second: -1 ise tek sebep yazılır. */
    static final class Result {
        int first = -1, second = -1;
        boolean unsure;
    }

    static Result result(Table t, Facts f, int[] answer) {
        double[] p = chances(t, f, answer);
        Result r = new Result();
        int b = -1;
        for (int i = 0; i < p.length; i++) {
            if (r.first < 0 || p[i] > p[r.first]) {
                b = r.first;
                r.first = i;
            } else if (b < 0 || p[i] > p[b]) b = i;
        }
        r.unsure = p[r.first] < UNSURE;
        if (p[b] >= 0.55 * p[r.first]) r.second = b;
        return r;
    }

    // ---------- öneri ----------

    /** Bir öneri bu kadar kez denenmeden sıra değişmez. */
    static final int TRIES = 8;

    /** İki öneriden hangisi: ilki denenir, yeterince denenip çoğunlukla işe yaramadıysa öteki, sonra iyi gelen. */
    static int choose(List<Log> logs, String[] keys) {
        int[] tried = new int[2], well = new int[2];
        for (Log l : logs) {
            if (l.outcome != 1 && l.outcome != 2) continue;
            for (int k = 0; k < 2; k++) {
                if (!keys[k].equals(l.action)) continue;
                tried[k]++;
                if (l.outcome == 1) well[k]++;
            }
        }
        double a = (well[0] + 2.0) / (tried[0] + 4), b = (well[1] + 2.0) / (tried[1] + 4);
        if (tried[0] < TRIES || a >= 0.5) return 0;
        return tried[1] < TRIES || b > a ? 1 : 0;
    }

    // ---------- yorgun ve iyi anları kıyaslama ----------

    /** Sebebi en doğrudan soran kart: {soru, taraf}; yoksa null. */
    static int[] card(int cause) {
        if (cause < 0 || cause >= C) return null;
        String[][] map = {{"uykusuz", "uyku", "0"}, {"bolunmus", "uyku", "1"}, {"agir", "yemek", "0"}, {"ac", "yemek", "1"}, {"su", "icecek", "0"}, {"kafein", "icecek", "1"},
            {"oturma", "hareket", "0"}, {"yorma", "hareket", "1"}, {"havasiz", "yer", "0"}, {"isik", "yer", "1"}, {"ekran", "ugras", "0"}, {"odak", "ugras", "1"},
            {"dusunce", "zihin", "0"}, {"sikinti", "zihin", "1"}, {"soguk", "azonce", "0"}, {"kalabalik", "azonce", "1"}};
        for (String[] m : map) if (m[0].equals(WhyTables.CAUSE[cause])) return new int[] {question(m[1]), Integer.parseInt(m[2])};
        return null;
    }

    /** İki tarafta da soru en az bu kadar cevaplanmadan kıyas yapılmaz. */
    static final int COMPARE = 10;

    /** {bu cevabı verdiği an sayısı, onların kaçında iyiydi}; veri azsa null. */
    static int[] compare(List<Log> logs, int[] card) {
        if (card == null) return null;
        int[] asked = new int[2], same = new int[2];
        for (Log l : logs) {
            int a = l.answer[card[0]], side = l.tired ? 0 : 1;
            if (a < 0) continue;
            asked[side]++;
            if (a == card[1]) same[side]++;
        }
        if (asked[0] < COMPARE || asked[1] < COMPARE || same[0] + same[1] < 5) return null;
        return new int[] {same[0] + same[1], same[1]};
    }

    /** İyiyken sorulacak ortak soru: yorgunken çok, iyiyken az cevaplanmış olan. */
    static int shared(List<Log> logs) {
        int[] tired = new int[Q], good = new int[Q];
        for (Log l : logs) for (int q = 0; q < Q; q++) if (l.answer[q] >= 0) (l.tired ? tired : good)[q]++;
        int best = question("hareket");
        double most = -1;
        for (int q = 0; q < Q; q++) {
            String k = WhyTables.QUESTION[q];
            if (k.equals("hal") || k.equals("suphe")) continue; // iyiyken anlamı yok
            double want = (tired[q] + (q == question("hareket") ? 0.5 : 0)) / (1.0 + good[q]);
            if (want > most) {
                most = want;
                best = q;
            }
        }
        return best;
    }

    /** Üç haftadır çoğu gün yorgun ve öneriler tutmuyor: bu artık widget'ın işi değil. */
    static boolean seeDoctor(List<Log> logs, long now, long offset) {
        java.util.TreeSet<Long> tired = new java.util.TreeSet<>(), good = new java.util.TreeSet<>();
        int well = 0, tries = 0;
        long first = Long.MAX_VALUE;
        for (Log l : logs) {
            first = Math.min(first, l.at);
            if (now - l.at > 21 * DAY) continue;
            (l.tired ? tired : good).add(Math.floorDiv(l.at + offset, DAY));
            if (l.outcome == 1) well++;
            if (l.outcome == 1 || l.outcome == 2) tries++;
        }
        good.removeAll(tired);
        return now - first >= 20 * DAY && tired.size() >= 12 && tired.size() >= 3 * good.size() && (tries < 4 || well * 3 < tries);
    }
}
