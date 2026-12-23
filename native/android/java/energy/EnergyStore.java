package com.ozkan.widgets.energy;

import android.content.Context;
import android.content.SharedPreferences;

import com.ozkan.widgets.sleep.SleepBridge;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.TreeMap;

/** Enerji widget'ının verisi: sadece telefonda, SharedPreferences. */
final class EnergyStore {
    private EnergyStore() {}

    /** Bu süre içinde verilen ikinci puan yenisi değil, düzeltmedir. */
    static final long CORRECTS = 45 * EnergyModel.MIN;
    private static final int KEEP = 1500;

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("energy_widget", Context.MODE_PRIVATE);
    }

    static EnergyModel.Inputs inputs(Context c, long now) {
        SharedPreferences p = prefs(c);
        EnergyModel.Inputs in = new EnergyModel.Inputs();
        in.now = now;
        in.offset = TimeZone.getDefault().getOffset(now);
        in.need = SleepBridge.need(c);
        in.debt = SleepBridge.debt(c);
        for (long[] n : SleepBridge.nights(c)) in.nights.put(n[0], new EnergyModel.Night((int) n[1], (int) n[2], (int) n[3]));
        for (Map.Entry<Long, double[]> e : parse(p.getString("hours", ""), 2).entrySet()) in.hours.put(e.getKey(), new int[] {(int) e.getValue()[0], (int) e.getValue()[1]});
        for (Map.Entry<Long, double[]> e : parse(p.getString("hrv", ""), 1).entrySet()) in.hrv.put(e.getKey(), e.getValue()[0]);
        for (Map.Entry<Long, double[]> e : parse(p.getString("rhr", ""), 1).entrySet()) in.rhr.put(e.getKey(), e.getValue()[0]);
        in.weather = parse(p.getString("weather", ""), 3);
        in.ratings = ratings(c);
        return in;
    }

    static EnergyModel.Forecast forecast(Context c) {
        return EnergyModel.forecast(inputs(c, System.currentTimeMillis()));
    }

    // ---------- seriler: "anahtar:değer:değer;" ----------

    static String join(TreeMap<Long, double[]> map) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<Long, double[]> e : map.entrySet()) {
            b.append(e.getKey());
            for (double v : e.getValue()) b.append(':').append(v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.3f", v));
            b.append(';');
        }
        return b.toString();
    }

    static TreeMap<Long, double[]> parse(String raw, int values) {
        TreeMap<Long, double[]> out = new TreeMap<>();
        for (String part : raw.split(";")) {
            String[] f = part.split(":");
            if (f.length != values + 1) continue;
            try {
                double[] v = new double[values];
                for (int i = 0; i < values; i++) v[i] = Double.parseDouble(f[i + 1]);
                out.put(Long.parseLong(f[0]), v);
            } catch (NumberFormatException ignored) {
                // bozuk kayıt: atla
            }
        }
        return out;
    }

    static void put(Context c, String key, TreeMap<Long, double[]> map) {
        prefs(c).edit().putString(key, join(map)).apply();
    }

    // ---------- puanlar: her satır "dakika|puan|temel|gösterilen|ad=değer,..." ----------

    static List<EnergyModel.Rating> ratings(Context c) {
        List<EnergyModel.Rating> out = new ArrayList<>();
        for (String line : prefs(c).getString("ratings", "").split("\n")) {
            String[] p = line.split("\\|", -1);
            if (p.length != 5) continue;
            try {
                double[] f = new double[EnergyModel.K];
                for (String kv : p[4].split(",")) {
                    int eq = kv.indexOf('=');
                    if (eq < 0) continue;
                    for (int i = 0; i < EnergyModel.K; i++) if (EnergyModel.KEY[i].equals(kv.substring(0, eq))) f[i] = Double.parseDouble(kv.substring(eq + 1));
                }
                out.add(new EnergyModel.Rating(Long.parseLong(p[0]) * EnergyModel.MIN, Integer.parseInt(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]), f));
            } catch (NumberFormatException ignored) {
                // bozuk satır: atla
            }
        }
        return out;
    }

    private static void save(Context c, List<EnergyModel.Rating> all) {
        StringBuilder b = new StringBuilder();
        for (EnergyModel.Rating r : all.subList(Math.max(0, all.size() - KEEP), all.size())) {
            b.append(r.at / EnergyModel.MIN).append('|').append(r.value).append('|').append(String.format(Locale.ROOT, "%.2f|%.1f|", r.base, r.shown));
            for (int i = 0; i < EnergyModel.K; i++) if (r.f[i] != 0) b.append(EnergyModel.KEY[i]).append('=').append(String.format(Locale.ROOT, "%.3f", r.f[i])).append(',');
            b.append('\n');
        }
        prefs(c).edit().putString("ratings", b.toString()).apply();
    }

    /** Puanı kaydeder. Az önce verilenin aynısına basmak onu siler. Dönüş: puan duruyor mu; gün verisi yoksa null. */
    static Boolean rate(Context c, int value) {
        long now = System.currentTimeMillis();
        List<EnergyModel.Rating> all = ratings(c);
        EnergyModel.Rating last = all.isEmpty() ? null : all.get(all.size() - 1);
        boolean fix = last != null && now - last.at < CORRECTS;
        if (fix) all.remove(all.size() - 1);
        if (!fix || last.value != value) {
            // Gösterilen tahmin, düzeltilen puan sayılmadan hesaplanır: yoksa isabet olduğundan iyi görünür.
            EnergyModel.Inputs in = inputs(c, now);
            in.ratings = all;
            EnergyModel.Forecast f = EnergyModel.forecast(in);
            if (!f.ready) return null;
            all.add(new EnergyModel.Rating(now, value, f.base, f.now, f.f));
            save(c, all);
            return true;
        }
        save(c, all);
        return false;
    }

    /** Son puanlarda tahmin ortalama kaç puan şaştı. Az puan varsa -1. */
    static int miss(List<EnergyModel.Rating> all) {
        if (all.size() < 5) return -1;
        List<EnergyModel.Rating> recent = all.subList(Math.max(0, all.size() - 20), all.size());
        double sum = 0;
        for (EnergyModel.Rating r : recent) sum += Math.abs(r.shown - EnergyModel.target(r.value));
        return (int) Math.round(sum / recent.size());
    }
}
