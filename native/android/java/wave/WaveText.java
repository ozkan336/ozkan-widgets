package com.ozkan.widgets.wave;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Locale;

/** Dalganın bütün cümleleri. */
final class WaveText {
    private WaveText() {}

    /** Listedeki altı dilim: ad, WaveModel'deki sırası. */
    static final String[] NAME = {"Mahmurluk", "Zirve", "Dip", "2. zirve", "Yavaşlama", "Uyku"};
    static final int[] PHASE = {WaveModel.GROGGY, WaveModel.PEAK, WaveModel.DIP, WaveModel.EVENING, WaveModel.WIND, WaveModel.WINDOW};

    /** Üstteki küçük satır: neredesin ya da neye kaldı. */
    static String line(WaveModel.Wave w, long now) {
        if (morning(w, now)) return "Fitbit bekleniyor";
        String where = where(w, now);
        return w.fresh ? where : where.endsWith(" kalan") ? where.replace(" kalan", " tahmini") : where + ", tahmini";
    }

    /** Uyku saati çoktan geçti, gecenin kaydı yok: "Yat artık" demenin anlamı kalmadı. */
    private static boolean morning(WaveModel.Wave w, long now) {
        return w.phase(now) == WaveModel.LATE && w.waiting(now) && now > w.from[WaveModel.LATE] + 3 * WaveModel.HOUR;
    }

    private static String where(WaveModel.Wave w, long now) {
        int p = w.phase(now);
        if (p == WaveModel.PEAK || p == WaveModel.EVENING) return "Zirvedesin";
        if (p == WaveModel.DIP) return "Diptesin";
        if (p == WaveModel.WINDOW) return "Uyku saatin";
        if (p == WaveModel.LATE) return "Uyku saatin geçti";
        int next = next(w, now);
        return next == WaveModel.DIP ? "Dibe kalan" : next == WaveModel.WINDOW ? "Uykuya kalan" : "Zirveye kalan";
    }

    /** Büyük yazı: dilimin bitmesine ya da sıradakine kalan süre. */
    static String hero(WaveModel.Wave w, long now) {
        int p = w.phase(now);
        if (p == WaveModel.WINDOW) return "Yatma vakti";
        if (p == WaveModel.LATE) return morning(w, now) ? "Günaydın" : "Yat artık";
        if (p == WaveModel.PEAK || p == WaveModel.DIP || p == WaveModel.EVENING) return left(w.from[p + 1] - now) + " daha";
        return left(w.from[next(w, now)] - now);
    }

    /** Sıradaki dilim. Olmayan atlanır: geç kalkınca sabah zirvesi uykuda kalmış olabilir. */
    private static int next(WaveModel.Wave w, long now) {
        for (int p : new int[] {WaveModel.PEAK, WaveModel.DIP, WaveModel.EVENING}) if (w.has(p) && w.from[p] > now) return p;
        return WaveModel.WINDOW;
    }

    /** Beş dakikaya yukarı yuvarlar: widget da beş dakikada bir yenilenir. */
    static String left(long ms) {
        long m = Math.max(5, (ms + 5 * WaveModel.MIN - 1) / (5 * WaveModel.MIN) * 5);
        return m < 60 ? m + " dk" : m % 60 == 0 ? m / 60 + " sa" : m / 60 + " sa " + m % 60 + " dk";
    }

    static String clock(long at) {
        ZonedDateTime t = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault());
        return String.format(Locale.ROOT, "%02d:%02d", t.getHour(), t.getMinute());
    }

    static long day(long at) {
        return Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay();
    }

    static String span(WaveModel.Wave w, int phase) {
        if (!w.has(phase)) return phase == WaveModel.PEAK ? "uykuda geçti" : "bugün yok";
        return clock(w.from[phase]) + " – " + clock(w.from[phase + 1]);
    }

    /** Ekran okuyucu için dalganın sözlü hali. */
    static String spoken(WaveModel.Wave w) {
        StringBuilder b = new StringBuilder("Bugünün dalgası");
        for (int i = 0; i < NAME.length; i++) if (w.has(PHASE[i])) b.append(", ").append(NAME[i]).append(' ').append(clock(w.from[PHASE[i]]));
        return b.toString();
    }
}
