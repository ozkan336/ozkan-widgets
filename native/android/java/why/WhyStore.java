package com.ozkan.widgets.why;

import android.content.Context;
import android.content.SharedPreferences;

import com.ozkan.widgets.sleep.SleepBridge;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.TreeMap;

/** Widget'ın verisi, kayıtları ve o anki adımı: sadece telefonda, SharedPreferences. */
final class WhyStore {
    private WhyStore() {}

    private static final int KEEP = 1500;
    static final int NAME_MAX = 28, HELP_MAX = 60, OWN_MAX = 20;

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("why_widget", Context.MODE_PRIVATE);
    }

    static WhyModel.Inputs inputs(Context c, long now, double lux) {
        SharedPreferences p = prefs(c);
        WhyModel.Inputs in = new WhyModel.Inputs();
        in.now = now;
        in.offset = offset(now);
        in.need = SleepBridge.need(c);
        in.lux = lux;
        for (long[] n : SleepBridge.fitbitNights(c)) in.nights.put(n[0], new WhyModel.Night((int) n[1], (int) n[2], (int) n[3]));
        in.hours = parse(p.getString("hours", ""), 2);
        in.weather = parse(p.getString("weather", ""), 3);
        long today = WhyModel.localDay(in, now);
        in.hrv = series(p, "hrv", today);
        in.rhr = series(p, "rhr", today);
        in.dayHrv = flat(parse(p.getString("day_hrv", ""), 1));
        for (Map.Entry<Long, double[]> e : parse(p.getString("screen", ""), 1).entrySet()) in.screen.put(e.getKey(), e.getValue()[0] > 0);
        return in;
    }

    static long offset(long now) {
        return TimeZone.getDefault().getOffset(now);
    }

    static WhyModel.Facts facts(Context c, long now, double lux) {
        return WhyModel.facts(inputs(c, now, lux));
    }

    /** Bugün Huawei ölçmüşse onun serisi, ölçmemiş ama Fitbit ölçmüşse Fitbit'in kendi serisi. */
    private static TreeMap<Long, Double> series(SharedPreferences p, String key, long today) {
        TreeMap<Long, Double> h = flat(parse(p.getString(key + "_h", ""), 1)), f = flat(parse(p.getString(key + "_f", ""), 1));
        return !h.containsKey(today) && f.containsKey(today) ? f : h;
    }

    private static TreeMap<Long, Double> flat(TreeMap<Long, double[]> map) {
        TreeMap<Long, Double> out = new TreeMap<>();
        for (Map.Entry<Long, double[]> e : map.entrySet()) out.put(e.getKey(), e.getValue()[0]);
        return out;
    }

    /** Ekran yoklaması: son bir gün durur. */
    static void screen(Context c, boolean on) {
        long minute = System.currentTimeMillis() / WhyModel.MIN;
        TreeMap<Long, double[]> all = parse(prefs(c).getString("screen", ""), 1);
        all.put(minute, new double[] {on ? 1 : 0});
        put(c, "screen", new TreeMap<>(all.tailMap(minute - 24 * 60)));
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

    // ---------- kayıtlar ve kendi sebepleri ----------

    static WhyModel.Personal personal(Context c) {
        WhyModel.Personal me = new WhyModel.Personal();
        JSONArray own = array(prefs(c).getString("own", "[]")), logs = array(prefs(c).getString("logs", "[]"));
        for (int i = 0; i < own.length(); i++) {
            JSONObject o = own.optJSONObject(i);
            if (o != null && !o.optString("k").isEmpty()) me.own.add(new WhyModel.Own(o.optString("k"), o.optString("n"), o.optString("h")));
        }
        for (int i = 0; i < logs.length(); i++) {
            JSONObject o = logs.optJSONObject(i);
            if (o != null) me.logs.add(log(o));
        }
        return me;
    }

    private static JSONArray array(String raw) {
        try {
            return new JSONArray(raw);
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    /** Cevaplar soru adıyla durur: soru eklenince ya da sırası değişince eski kayıt bozulmaz. */
    static JSONObject answers(int[] a) throws JSONException {
        JSONObject o = new JSONObject();
        for (int q = 0; q < WhyModel.Q; q++) if (a[q] >= 0) o.put(WhyTables.QUESTION[q], a[q]);
        return o;
    }

    static int[] answers(JSONObject o) {
        int[] a = WhyModel.blank();
        if (o != null) for (int q = 0; q < WhyModel.Q; q++) a[q] = Math.min(2, o.optInt(WhyTables.QUESTION[q], -1));
        return a;
    }

    private static WhyModel.Log log(JSONObject o) {
        WhyModel.Log l = new WhyModel.Log();
        l.at = o.optLong("t");
        l.tired = o.optInt("y") == 1;
        l.answer = answers(o.optJSONObject("a"));
        l.cause = o.optString("c");
        l.second = o.optString("c2");
        l.action = o.optString("k");
        l.truth = o.optString("d");
        l.outcome = o.optInt("r");
        l.good = o.optString("g");
        return l;
    }

    private static void save(Context c, List<WhyModel.Log> all) {
        JSONArray out = new JSONArray();
        try {
            for (WhyModel.Log l : all.subList(Math.max(0, all.size() - KEEP), all.size())) {
                out.put(new JSONObject().put("t", l.at).put("y", l.tired ? 1 : 0).put("a", answers(l.answer)).put("c", l.cause).put("c2", l.second)
                    .put("k", l.action).put("d", l.truth).put("r", l.outcome).put("g", l.good));
            }
        } catch (JSONException e) {
            return; // sayı ve yazıdan ibaret: olmaz
        }
        prefs(c).edit().putString("logs", out.toString()).apply();
    }

    static void add(Context c, WhyModel.Log l) {
        List<WhyModel.Log> all = personal(c).logs;
        all.add(l);
        save(c, all);
    }

    interface Change {
        void on(WhyModel.Log l);
    }

    /** at anındaki kaydı değiştirir. */
    static void change(Context c, long at, Change change) {
        List<WhyModel.Log> all = personal(c).logs;
        for (WhyModel.Log l : all) if (l.at == at) change.on(l);
        save(c, all);
    }

    static void remove(Context c, long at) {
        List<WhyModel.Log> all = personal(c).logs;
        all.removeIf(l -> l.at == at);
        save(c, all);
    }

    static String clean(String raw, int max) {
        String s = raw.replaceAll("\\s+", " ").trim();
        if (s.length() > max) s = s.substring(0, max).trim();
        return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(WhyText.TR) + s.substring(1);
    }

    /** Kendi yazdığı sebep; aynı adda hazır ya da eski biri varsa onun anahtarı. Ad boşsa ya da yer yoksa null. */
    static String own(Context c, String rawName, String rawHelp) {
        String name = clean(rawName, NAME_MAX), help = clean(rawHelp, HELP_MAX);
        if (name.isEmpty()) return null;
        for (int i = 0; i < WhyModel.C; i++) if (WhyTables.NAME[i].toLowerCase(WhyText.TR).equals(name.toLowerCase(WhyText.TR))) return WhyTables.CAUSE[i];
        WhyModel.Personal me = personal(c);
        String key = null;
        long biggest = 0;
        for (int i = 0; i < me.own.size(); i++) {
            WhyModel.Own o = me.own.get(i);
            biggest = Math.max(biggest, Long.parseLong(o.key.substring(1)));
            if (!o.name.toLowerCase(WhyText.TR).equals(name.toLowerCase(WhyText.TR))) continue;
            key = o.key;
            if (!help.isEmpty()) me.own.set(i, new WhyModel.Own(key, o.name, help));
        }
        if (key == null) {
            if (me.own.size() >= OWN_MAX) return null;
            key = "+" + (biggest + 1);
            me.own.add(new WhyModel.Own(key, name, help));
        }
        saveOwn(c, me.own);
        return key;
    }

    static void forget(Context c, String key) {
        WhyModel.Personal me = personal(c);
        me.own.removeIf(o -> o.key.equals(key));
        saveOwn(c, me.own);
        for (WhyModel.Log l : me.logs) if (l.truth.equals(key)) l.truth = "";
        save(c, me.logs);
    }

    private static void saveOwn(Context c, List<WhyModel.Own> own) {
        JSONArray out = new JSONArray();
        try {
            for (WhyModel.Own o : own) out.put(new JSONObject().put("k", o.key).put("n", o.name).put("h", o.help));
        } catch (JSONException e) {
            return;
        }
        prefs(c).edit().putString("own", out.toString()).apply();
    }

    /** Eski enerji widget'ının puan ve etiketleri: Özkan 25 Aralık 2026'da silinmesini onayladı. */
    static void dropEnergy(Context c) {
        if (prefs(c).getBoolean("energy_gone", false)) return;
        c.deleteSharedPreferences("energy_widget");
        android.app.job.JobScheduler js = c.getSystemService(android.app.job.JobScheduler.class);
        if (js != null) {
            js.cancel(7302);
            js.cancel(7303);
        }
        prefs(c).edit().putBoolean("energy_gone", true).apply();
    }
}
