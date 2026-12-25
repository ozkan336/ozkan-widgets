package com.ozkan.widgets.battery;

import android.content.Context;
import android.content.SharedPreferences;

import com.ozkan.widgets.sleep.SleepBridge;

import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.TreeMap;

/** Pilin verisi: sadece telefonda, SharedPreferences. Seriler "anahtar:değer:değer;" biçiminde. */
final class BatteryStore {
    private BatteryStore() {}

    /** Aynı tarafa üst üste basış bundan sık sayılmaz; ters düğme bu süre içinde sonuncuyu geri alır. */
    static final long UNDO = 15 * BatteryModel.MIN;
    private static final int KEEP_FIXES = 60;

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("battery_widget", Context.MODE_PRIVATE);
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

    static String join(TreeMap<Long, double[]> map) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<Long, double[]> e : map.entrySet()) {
            b.append(e.getKey());
            for (double v : e.getValue()) b.append(':').append(v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.3f", v));
            b.append(';');
        }
        return b.toString();
    }

    static TreeMap<Long, double[]> series(Context c, String key, int values) {
        return parse(prefs(c).getString(key, ""), values);
    }

    static void put(Context c, String key, TreeMap<Long, double[]> map) {
        prefs(c).edit().putString(key, join(map)).apply();
    }

    private static void fill(TreeMap<Long, Double> into, TreeMap<Long, double[]> from) {
        for (Map.Entry<Long, double[]> e : from.entrySet()) into.put(e.getKey(), e.getValue()[0]);
    }

    static BatteryModel.Inputs inputs(Context c, long now) {
        BatteryModel.Inputs in = new BatteryModel.Inputs();
        in.now = now;
        in.offset = TimeZone.getDefault().getOffset(now);
        in.need = SleepBridge.need(c);
        // uyku: başlangıç dakikası → bitiş dakikası, uyunan, derin + REM
        for (Map.Entry<Long, double[]> e : series(c, "sleeps", 3).entrySet()) {
            double[] v = e.getValue();
            in.sleeps.add(new BatteryModel.Sleep(e.getKey() * BatteryModel.MIN, (long) v[0] * BatteryModel.MIN, (int) v[1], (int) v[2]));
        }
        for (Map.Entry<Long, double[]> e : series(c, "slots", 3).entrySet()) {
            double[] v = e.getValue();
            in.slots.put(e.getKey(), new BatteryModel.Slot((int) v[0], (int) v[1] == BatteryModel.BAND ? BatteryModel.BAND : BatteryModel.WATCH, (int) v[2]));
        }
        for (int src = 0; src < 2; src++) {
            fill(in.hrv.get(src), series(c, "hrv" + src, 1));
            fill(in.rhr.get(src), series(c, "rhr" + src, 1));
        }
        fill(in.dayHrv, series(c, "day_hrv", 1));
        in.fixes = fixes(c);
        return in;
    }

    static BatteryModel.Forecast forecast(Context c) {
        return BatteryModel.forecast(inputs(c, System.currentTimeMillis()));
    }

    static TreeMap<Long, Integer> fixes(Context c) {
        TreeMap<Long, Integer> out = new TreeMap<>();
        for (Map.Entry<Long, double[]> e : series(c, "fixes", 1).entrySet()) out.put(e.getKey(), e.getValue()[0] > 0 ? 1 : -1);
        return out;
    }

    /** Düzeltmeyi kaydeder. Az önceki ters yöndeyse onu geri alır. Dönüş: ekranda söylenecek söz. */
    static String fix(Context c, int way, long now) {
        TreeMap<Long, double[]> all = series(c, "fixes", 1);
        Map.Entry<Long, double[]> last = all.lastEntry();
        String says;
        if (last != null && now - last.getKey() < UNDO && last.getValue()[0] * way < 0) {
            all.remove(last.getKey());
            says = "Düzeltme geri alındı";
        } else {
            all.put(now, new double[] {way});
            while (all.size() > KEEP_FIXES) all.pollFirstEntry();
            says = way > 0 ? "Pil yukarı alındı, öğrendim" : "Pil aşağı alındı, öğrendim";
        }
        put(c, "fixes", all);
        return says;
    }
}
