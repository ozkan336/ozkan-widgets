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

    /** Üstteki küçük satır: şu an neredesin. */
    static String line(WaveModel.Wave w, long now) {
        String[] s = {"Mahmurluk", "Yükseliyorsun", "Zirvedesin", "Düşüyorsun", "Dip saatin", "Toparlıyorsun", "2. zirvedesin", "Yavaşlıyorsun", "Uyku saatin", "Uyku saatin geçti"};
        return s[w.phase(now)] + (w.fresh ? "" : ", tahmini");
    }

    /** Büyük yazı: sıradaki dönüşe ne kadar var. */
    static String hero(WaveModel.Wave w, long now) {
        int p = w.phase(now);
        if (p == WaveModel.WINDOW) return "Yatma vakti";
        if (p == WaveModel.LATE) return "Yat artık";
        if (p == WaveModel.PEAK || p == WaveModel.DIP || p == WaveModel.EVENING) return left(w.from[p + 1] - now) + " daha";
        // Olmayan dilim atlanır: geç kalkınca sabah zirvesi uykuda kalmış olabilir.
        int[] next = {WaveModel.PEAK, WaveModel.DIP, WaveModel.EVENING};
        String[] to = {"Zirveye ", "Dibe ", "Zirveye "};
        for (int i = 0; i < next.length; i++) if (w.has(next[i]) && w.from[next[i]] > now) return to[i] + left(w.from[next[i]] - now);
        return "Uykuya " + left(w.from[WaveModel.WINDOW] - now);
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
