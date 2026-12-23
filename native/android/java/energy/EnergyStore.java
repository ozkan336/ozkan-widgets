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
        in.events = events(c);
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
                    for (int i = 0; i < EnergyModel.BASE; i++) if (EnergyModel.KEY[i].equals(kv.substring(0, eq))) f[i] = Double.parseDouble(kv.substring(eq + 1));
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
            for (int i = 0; i < EnergyModel.BASE; i++) if (r.f[i] != 0) b.append(EnergyModel.KEY[i]).append('=').append(String.format(Locale.ROOT, "%.3f", r.f[i])).append(',');
            b.append('\n');
        }
        prefs(c).edit().putString("ratings", b.toString()).apply();
    }

    /** Puanı kaydeder. Az önce verilenin aynısına basmak onu siler. Dönüş: puan duruyor mu; gün verisi yoksa null. */
    static Boolean rate(Context c, int value) {
        long now = System.currentTimeMillis();
        List<EnergyModel.Rating> all = ratings(c);
        EnergyModel.Rating last = all.isEmpty() ? null : all.get(all.size() - 1);
        boolean fix = last != null && now - last.at < EnergyModel.CORRECTS;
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

    // ---------- etiketler: "tags" her satır "yer|süren mi|ad", "events" her satır "başlangıç dakikası|yer|bitiş dakikası (0: yok)" ----------

    static final class Tag {
        final int id;
        final boolean timed;
        final String name;

        Tag(int id, boolean timed, String name) {
            this.id = id;
            this.timed = timed;
            this.name = name;
        }
    }

    /** v1.0.9'un hazır etiketleri: sadece kullanılmış olanlar Özkan'ın listesine taşınır. */
    private static final String[][] OLD = {{"spor", "1", "Spor"}, {"kafein", "0", "Kafein"}, {"yemek", "0", "Yemek"}, {"sekerleme", "1", "Şekerleme"}, {"oyun", "1", "Oyun"}, {"muzik", "1", "Müzik"}};
    private static final Locale TR = Locale.forLanguageTag("tr");
    static final int NAME_MAX = 24;
    /** Yanlış dokunuşu geri almak için: sürenlerde bu kadar, anlıklarda CORRECTS kadar süre var. */
    private static final long SLIP = 3 * EnergyModel.MIN;

    static List<Tag> tags(Context c) {
        SharedPreferences p = prefs(c);
        if (!p.contains("tags")) {
            String events = p.getString("events", "");
            StringBuilder kept = new StringBuilder();
            int id = 0;
            for (String[] o : OLD) {
                if (!events.contains("|" + o[0] + "|")) continue;
                events = events.replace("|" + o[0] + "|", "|" + id + "|");
                kept.append(id++).append('|').append(o[1]).append('|').append(o[2]).append('\n');
            }
            p.edit().putString("events", events).putString("tags", kept.toString()).apply();
        }
        List<Tag> out = new ArrayList<>();
        for (String line : p.getString("tags", "").split("\n")) {
            String[] f = line.split("\\|", 3);
            if (f.length != 3) continue;
            try {
                int id = Integer.parseInt(f[0]);
                if (id >= 0 && id < EnergyModel.TAGS) out.add(new Tag(id, f[1].equals("1"), f[2]));
            } catch (NumberFormatException ignored) {
                // bozuk satır: atla
            }
        }
        return out;
    }

    private static void saveTags(Context c, List<Tag> all) {
        StringBuilder b = new StringBuilder();
        for (Tag t : all) b.append(t.id).append('|').append(t.timed ? 1 : 0).append('|').append(t.name).append('\n');
        prefs(c).edit().putString("tags", b.toString()).apply();
    }

    static String clean(String name) {
        String s = name.replaceAll("[|\\s]+", " ").trim();
        if (s.length() > NAME_MAX) s = s.substring(0, NAME_MAX).trim();
        return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(TR) + s.substring(1);
    }

    private static Tag named(List<Tag> all, String name) {
        for (Tag t : all) if (t.name.toLowerCase(TR).equals(name.toLowerCase(TR))) return t;
        return null;
    }

    /** Yeni etiket; aynı adda varsa onu verir. Ad boşsa ya da yer kalmadıysa null. */
    static Tag add(Context c, String raw, boolean timed) {
        String name = clean(raw);
        List<Tag> all = tags(c);
        if (name.isEmpty()) return null;
        Tag same = named(all, name);
        if (same != null) return same;
        for (int id = 0; id < EnergyModel.TAGS; id++) {
            boolean free = true;
            for (Tag t : all) free &= t.id != id;
            if (!free) continue;
            Tag t = new Tag(id, timed, name);
            all.add(t);
            saveTags(c, all);
            return t;
        }
        return null;
    }

    /** Ad boşsa ya da başka bir etiketinkiyse değişmez. */
    static boolean rename(Context c, Tag tag, String raw) {
        String name = clean(raw);
        List<Tag> all = tags(c);
        Tag same = named(all, name);
        if (name.isEmpty() || same != null && same.id != tag.id) return false;
        for (int i = 0; i < all.size(); i++) if (all.get(i).id == tag.id) all.set(i, new Tag(tag.id, tag.timed, name));
        saveTags(c, all);
        return true;
    }

    /** Etiketi kullanımlarıyla siler; yeri sonraki etikete kalır. */
    static void delete(Context c, Tag tag) {
        List<EnergyModel.Event> events = events(c);
        events.removeIf(e -> e.tag == tag.id);
        saveEvents(c, events);
        List<Tag> all = tags(c);
        all.removeIf(t -> t.id == tag.id);
        saveTags(c, all);
    }

    static String tagName(Context c, int id) {
        for (Tag t : tags(c)) if (t.id == id) return t.name;
        return "Etiket";
    }

    static List<EnergyModel.Event> events(Context c) {
        List<Tag> tags = tags(c); // eski kayıtları da taşır, önce çağrılmalı
        List<EnergyModel.Event> out = new ArrayList<>();
        for (String line : prefs(c).getString("events", "").split("\n")) {
            String[] p = line.split("\\|");
            if (p.length != 3) continue;
            try {
                int id = Integer.parseInt(p[1]);
                for (Tag t : tags) if (t.id == id) out.add(new EnergyModel.Event(id, t.timed, Long.parseLong(p[0]) * EnergyModel.MIN, Long.parseLong(p[2]) * EnergyModel.MIN));
            } catch (NumberFormatException ignored) {
                // bozuk satır: atla
            }
        }
        return out;
    }

    static void saveEvents(Context c, List<EnergyModel.Event> all) {
        List<EnergyModel.Event> sorted = new ArrayList<>(all);
        sorted.sort((a, b) -> Long.compare(a.start, b.start));
        StringBuilder b = new StringBuilder();
        for (EnergyModel.Event e : sorted.subList(Math.max(0, sorted.size() - KEEP), sorted.size())) {
            b.append(e.start / EnergyModel.MIN).append('|').append(e.tag).append('|').append(e.end / EnergyModel.MIN).append('\n');
        }
        prefs(c).edit().putString("events", b.toString()).apply();
    }

    /** Düğme şu an yanıyor mu: süren etiket ya da az önce basılmış anlık. */
    static boolean active(List<EnergyModel.Event> all, int tag, long now) {
        for (EnergyModel.Event e : all) if (e.tag == tag && (e.timed ? e.running(now) : now - e.start < EnergyModel.CORRECTS)) return true;
        return false;
    }

    /** Etikete dokunuş: başlatır, bitirir ya da yanlış dokunuşu geri alır. Dönüş: ekranda söylenecek söz. */
    static String tap(Context c, Tag tag, long now) {
        List<EnergyModel.Event> all = events(c);
        EnergyModel.Event last = null;
        for (EnergyModel.Event e : all) if (e.tag == tag.id) last = e;
        String says;
        if (!tag.timed) {
            if (last != null && now - last.start < EnergyModel.CORRECTS) {
                all.remove(last);
                says = tag.name + " silindi";
            } else {
                all.add(new EnergyModel.Event(tag.id, false, now, 0));
                says = tag.name + " kaydedildi";
            }
        } else if (last != null && last.running(now)) {
            all.remove(last);
            if (now - last.start < SLIP) {
                says = tag.name + " silindi";
            } else {
                all.add(new EnergyModel.Event(tag.id, true, last.start, now));
                long m = (now - last.start) / EnergyModel.MIN;
                says = tag.name + " bitti, " + (m < 60 ? m + " dk" : m / 60 + " sa " + m % 60 + " dk") + ". Enerjini de ver";
            }
        } else if (last != null && last.end > 0 && now - last.end < SLIP) {
            all.remove(last);
            all.add(new EnergyModel.Event(tag.id, true, last.start, 0));
            says = tag.name + " sürüyor";
        } else {
            all.add(new EnergyModel.Event(tag.id, true, now, 0));
            says = tag.name + " başladı, bitince yine bas";
        }
        saveEvents(c, all);
        return says;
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
