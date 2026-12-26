package com.ozkan.widgets.wave;

import java.util.ArrayList;
import java.util.List;

/**
 * SAFTE, saf Java: Rise'ın enerji takviminin üstüne kurulu olduğunu söylediği model (Hursh ve ark. 2004; US7207938B2, süresi dolmuş patent).
 * Uyku bir depoyu doldurur, uyanıklık boşaltır; üstüne 24 ve 12 saatlik iki dalga ve kalkış mahmurluğu biner. Sabah zirvesi, öğle dibi
 * ve akşam zirvesi elle konmaz, bu toplamdan kendiliğinden çıkar. Sabitler patentin 1. tablosundandır, elleme.
 */
final class WaveSafte {
    private WaveSafte() {}

    static final double FULL = 2880, USE = 0.5, SLEEPY = 0.55, FEEDBACK = 0.0026243, MOST = 4.4, FIXED = 7, VARIABLE = 5, BETA = 0.5, SECOND = 3, INERTIA = 5, INERTIA_TIME = 0.04;
    /** Akrofaz (24 saatlik dalganın tepesi), ortalama uyanık saatten 3 saat sonra; geç kayma günde 1, erken kayma günde 2/3 saat. */
    static final double AFTER_AWAKE = 3, DELAY = 1, ADVANCE = 2 / 3.0;
    /** Isı dibinden akrofaza saat: düzenli 8 saat uyuyanda WaveClock ile SAFTE'nin kendi kuralı bu arayla çakışır. */
    static final double LOW_TO_TOP = 13.2;
    static final int STEP = 5;

    static final class Sleep {
        final long bed, wake;       // ms
        final double efficiency;    // yatakta geçen sürenin uyunan payı

        Sleep(long bed, long wake, double efficiency) {
            this.bed = bed;
            this.wake = wake;
            this.efficiency = efficiency;
        }
    }

    /** t anının akrofaza uzaklığı, vücut saatiyle saat. tops: akrofazlar, sıralı, en az iki. */
    static double hour(List<Long> tops, long t) {
        int n = tops.size(), i = 0;
        while (i < n - 2 && t >= tops.get(i + 1)) i++;
        long a = tops.get(i), b = tops.get(i + 1);
        if (t < a) return (t - a) / (double) WaveModel.HOUR;
        if (t > b) return 24 + (t - b) / (double) WaveModel.HOUR;
        return 24.0 * (t - a) / (b - a);
    }

    static double circadian(double hour) {
        return Math.cos(2 * Math.PI * hour / 24) + BETA * Math.cos(4 * Math.PI * (hour - SECOND) / 24);
    }

    /** SAFTE'nin kendi saat kuralı: son üç uyanık dönemin ağırlıklı ortası + 3 saat, ona doğru günde sınırlı kayar. */
    static List<Long> topsFromSleep(List<Sleep> sleeps) {
        List<Long> out = new ArrayList<>();
        double[] weight = {1, 0.67, 0.33};
        double top = Double.NaN;
        for (int i = 0; i < sleeps.size(); i++) {
            long base = sleeps.get(i).wake;
            // Dönem i, i'nci kalkıştan sonraki yatışa kadardır. Sonuncusu daha bitmedi: önceki üçü kullanılır.
            double sum = 0, total = 0;
            for (int k = 0; k < 3; k++) {
                int j = i - 1 - k;
                if (j < 0) break;
                double middle = (sleeps.get(j).wake + (sleeps.get(j + 1).bed - sleeps.get(j).wake) / 2.0 - base) / WaveModel.HOUR;
                sum += weight[k] * (middle + 24 * (k + 1));
                total += weight[k];
            }
            if (total == 0) continue;
            double goal = sum / total + AFTER_AWAKE;        // bu kalkıştan kaç saat sonra
            if (Double.isNaN(top)) top = goal;
            else {
                top += 24 - (base - sleeps.get(i - 1).wake) / (double) WaveModel.HOUR; // aynı duvar saati
                top += Math.max(-ADVANCE, Math.min(DELAY, goal - top));
            }
            out.add(base + Math.round(top * WaveModel.HOUR));
        }
        return out;
    }

    /** from'dan to'ya 5 dakikada bir etkinlik. sleeps sıralı ve çakışmasız; from son kalkıştır. */
    static double[] run(List<Sleep> sleeps, List<Long> tops, long to) {
        long step = STEP * WaveModel.MIN, from = sleeps.get(sleeps.size() - 1).wake;
        double[] out = new double[(int) ((to - from) / step) + 1];
        double tank = FULL * 0.9, intensity = 1;
        long woke = 0;
        for (int i = 0; i < sleeps.size(); i++) {
            Sleep s = sleeps.get(i);
            if (i > 0) tank = Math.max(0, tank - USE * Math.max(0, s.bed - sleeps.get(i - 1).wake) / WaveModel.MIN);
            for (long t = s.bed; t < s.wake; t += step) {
                double part = Math.min(step, s.wake - t) / (double) WaveModel.MIN;
                intensity = Math.min(MOST, -SLEEPY * circadian(hour(tops, t)) + FEEDBACK * (FULL - tank));
                tank = Math.min(FULL, tank + Math.max(0, intensity) * part * s.efficiency);
            }
            woke = s.wake;
        }
        for (int i = 0; i < out.length; i++) {
            double awake = i * (double) STEP, left = Math.max(0, tank - USE * awake);
            double groggy = awake <= 120 ? INERTIA * Math.exp(-awake * INERTIA_TIME / Math.max(0.1, intensity)) : 0;
            out[i] = 100 * left / FULL + (FIXED + VARIABLE * (FULL - left) / FULL) * circadian(hour(tops, woke + i * step)) - groggy;
        }
        return out;
    }
}
