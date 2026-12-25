package com.ozkan.widgets.why;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Widget'ın o anki adımı: soru -> kartlar -> cümle -> bir saat sonra "denedin mi" -> yine soru. Widget de ekran da bunu kullanır. */
final class WhyFlow {
    private WhyFlow() {}

    /** Yarım kalan kart bu kadar bekler, sonra baştan. */
    static final long IDLE = 20 * WhyModel.MIN;
    static final long FOLLOW_AT = 60 * WhyModel.MIN, FOLLOW_UNTIL = 4 * WhyModel.HOUR;
    /** Sonradan sorulacak bir şeyi olmayan cümle ve iyi not bu kadar durur. */
    static final long STAY = 2 * WhyModel.HOUR;
    /** Kart dışındaki dokunuşlar. */
    static final int BACK = 3, AGAIN = 4;

    /** Ekranda ne var. cards: iki kart; değilse cümle. */
    static final class View {
        boolean cards, start, follow, back;
        String label = "", question = "", left = "", right = "", none = "";
        WhyText.Say say;
        /** Kaydın zamanı; cümle yoksa 0. */
        long log;
        boolean tired;
        /** Eski çizimdeki düğmeye geç basılırsa sayılmasın. */
        String token = "";
    }

    private static final class Step {
        String phase = "";              // "": başlangıç, "q": yorgun kartları, "g": iyi kartları, "say", "ok"
        long at;                        // son dokunuş
        int[] answer = WhyModel.blank();
        JSONArray order = new JSONArray();
        double lux = -1;
        int question = -1;              // ekrandaki soru
        int pair, shared = -1;          // iyi tarafın ikinci kartı ve ilk kartın cevabı
        long log;
        WhyText.Say say = new WhyText.Say();
    }

    private static Step load(Context c) {
        Step s = new Step();
        try {
            JSONObject o = new JSONObject(WhyStore.prefs(c).getString("step", "{}"));
            s.phase = o.optString("p");
            s.at = o.optLong("at");
            s.answer = WhyStore.answers(o.optJSONObject("a"));
            if (o.optJSONArray("o") != null) s.order = o.optJSONArray("o");
            s.lux = o.optDouble("l", -1);
            s.question = WhyModel.question(o.optString("q"));
            s.pair = Math.floorMod(o.optInt("n"), WhyText.GOOD.length);
            s.shared = o.optInt("sh", -1);
            s.log = o.optLong("t");
            JSONObject y = o.optJSONObject("s");
            if (y != null) {
                s.say.label = y.optString("l");
                s.say.title = y.optString("t");
                s.say.why = y.optString("w");
                s.say.act = y.optString("a");
                s.say.note = y.optString("n");
                s.say.key = y.optString("k");
            }
        } catch (JSONException e) {
            return new Step();
        }
        if (s.phase.equals("q") && s.question < 0 || s.phase.equals("g") && s.question < 0) return new Step();
        return s;
    }

    private static void save(Context c, Step s) {
        try {
            JSONObject o = new JSONObject().put("p", s.phase).put("at", s.at).put("a", WhyStore.answers(s.answer)).put("o", s.order).put("l", s.lux)
                .put("q", s.question < 0 ? "" : WhyTables.QUESTION[s.question]).put("n", s.pair).put("sh", s.shared).put("t", s.log)
                .put("s", new JSONObject().put("l", s.say.label).put("t", s.say.title).put("w", s.say.why).put("a", s.say.act).put("n", s.say.note).put("k", s.say.key));
            WhyStore.prefs(c).edit().putString("step", o.toString()).commit(); // hemen ardından çizilecek
        } catch (JSONException ignored) {
            // sayı ve yazıdan ibaret: olmaz
        }
    }

    /** Zamanı geçen adımı başa alır. "follow" ayrı saklanmaz, saatten çıkar. */
    private static Step current(Context c, long now) {
        Step s = load(c);
        long age = now - s.at;
        boolean over = age < 0 || (s.phase.equals("q") || s.phase.equals("g")) && age > IDLE
            || s.phase.equals("say") && age > (s.say.key.isEmpty() ? STAY : FOLLOW_UNTIL) || s.phase.equals("ok") && age > STAY;
        return over ? new Step() : s;
    }

    private static boolean follows(Step s, long now) {
        return s.phase.equals("say") && !s.say.key.isEmpty() && now - s.at >= FOLLOW_AT;
    }

    static View view(Context c, long now) {
        Step s = current(c, now);
        View v = new View();
        v.token = s.phase + s.at + "." + s.order.length() + (follows(s, now) ? "f" : "");
        v.log = s.log;
        if (s.phase.isEmpty()) {
            v.cards = v.start = true;
            v.label = "Şu an";
            v.question = "Yorgun musun?";
            v.left = "Yorgunum";
            v.right = "İyiyim";
        } else if (s.phase.equals("q") || s.phase.equals("g") && s.shared < 0) {
            String[] t = WhyTables.TEXT[s.question];
            v.cards = v.back = true;
            v.label = s.phase.equals("g") ? "İyisin, bir bakalım" : (s.order.length() + 1) + ". kart";
            v.question = t[0];
            v.left = t[1];
            v.right = t[2];
            v.none = "İkisi de değil";
        } else if (s.phase.equals("g")) {
            String[] t = WhyText.GOOD[s.pair];
            v.cards = v.back = true;
            v.label = "Son kart";
            v.question = t[0];
            v.left = t[1];
            v.right = t[2];
            v.none = "İkisi de değil";
        } else if (follows(s, now)) {
            v.cards = v.follow = true;
            v.label = "Bunu denedin mi?";
            v.question = s.say.act;
            v.left = "İyi geldi";
            v.right = "Değişmedi";
            v.none = "Denemedim";
        } else {
            v.say = s.say;
            v.tired = s.phase.equals("say");
        }
        return v;
    }

    /** Karta ya da alttaki yazıya dokunuş. token eskiyse hiçbir şey olmaz. lux: o an ölçülen ışık, yoksa -1. */
    static boolean tap(Context c, String token, int what, double lux, long now) {
        View v = view(c, now);
        if (token != null && !token.equals(v.token)) return false;
        Step s = current(c, now);
        if (what == AGAIN) {
            save(c, new Step());
            return true;
        }
        if (what == BACK) {
            back(s);
            s.at = now;
            if (s.phase.equals("q")) s.question = Math.max(0, s.question);
            save(c, s.phase.isEmpty() ? new Step() : s);
            return true;
        }
        if (what < WhyModel.LEFT || what > WhyModel.NONE || !v.cards || v.none.isEmpty() && what == WhyModel.NONE) return false;
        if (v.start) start(c, s, what == WhyModel.LEFT, lux, now);
        else if (v.follow) {
            WhyStore.change(c, s.log, l -> l.outcome = what + 1);
            s = new Step();
        } else if (s.phase.equals("q")) {
            s.answer[s.question] = what;
            s.order.put(WhyTables.QUESTION[s.question]);
            s.at = now;
            ask(c, s, now);
        } else if (s.shared < 0) {
            s.shared = what;
            s.answer[s.question] = what;
            s.at = now;
        } else {
            finishGood(c, s, what, now);
        }
        save(c, s);
        return true;
    }

    private static void back(Step s) {
        if (s.phase.equals("g") && s.shared >= 0) {
            s.shared = -1;
            s.answer = WhyModel.blank();
            return;
        }
        int n = s.order.length();
        if (!s.phase.equals("q") || n == 0) {
            s.phase = "";
            return;
        }
        s.question = WhyModel.question(s.order.optString(n - 1));
        s.order.remove(n - 1);
        if (s.question >= 0) s.answer[s.question] = -1;
        else s.phase = "";
    }

    private static void start(Context c, Step s, boolean tired, double lux, long now) {
        s.at = now;
        s.lux = lux;
        WhyModel.Personal me = WhyStore.personal(c);
        if (tired) {
            s.phase = "q";
            WhyText.Say plain = WhyText.plain(WhyStore.facts(c, now, lux));
            if (plain == null) ask(c, s, now);
            else said(c, s, plain, "", "", now);
        } else {
            s.phase = "g";
            s.question = WhyModel.shared(me.logs);
            int turn = WhyStore.prefs(c).getInt("pair", 0);
            s.pair = Math.floorMod(turn, WhyText.GOOD.length);
            WhyStore.prefs(c).edit().putInt("pair", (s.pair + 1) % WhyText.GOOD.length).apply();
        }
    }

    /** Sıradaki kartı seçer; yeterliyse cümleyi kurar. */
    private static void ask(Context c, Step s, long now) {
        WhyModel.Personal me = WhyStore.personal(c);
        WhyModel.Table t = new WhyModel.Table(me);
        WhyModel.Facts f = WhyStore.facts(c, now, s.lux);
        s.question = WhyModel.next(t, f, s.answer);
        if (s.question >= 0) return;
        WhyModel.Result r = WhyModel.result(t, f, s.answer);
        said(c, s, WhyText.tired(me, r, f, s.answer, WhyStore.offset(now)), WhyModel.keyOf(me, r.first), r.second < 0 ? "" : WhyModel.keyOf(me, r.second), now);
    }

    private static void said(Context c, Step s, WhyText.Say say, String cause, String second, long now) {
        WhyModel.Log l = new WhyModel.Log();
        l.at = now;
        l.tired = true;
        l.answer = s.answer.clone();
        l.cause = cause;
        l.second = second;
        l.action = say.key;
        WhyStore.add(c, l);
        s.phase = "say";
        s.say = say;
        s.log = now;
        if (!say.key.isEmpty()) WhySyncJob.soon(c, FOLLOW_AT);
    }

    private static void finishGood(Context c, Step s, int side, long now) {
        WhyModel.Log l = new WhyModel.Log();
        l.at = now;
        l.answer = s.answer.clone();
        l.good = s.pair + ":" + side;
        WhyStore.add(c, l);
        s.say = WhyText.good(WhyStore.personal(c), WhyStore.facts(c, now, s.lux), s.question, s.shared, s.pair, side);
        s.phase = "ok";
        s.log = now;
        s.at = now;
    }

    /** "Claude'a sor" mesajı: o anki veri, cevaplar ve cümle. */
    static String prompt(Context c, long now) {
        Step s = load(c);
        WhyModel.Personal me = WhyStore.personal(c);
        WhyModel.Log log = null;
        for (WhyModel.Log l : me.logs) if (l.at == s.log && l.tired) log = l;
        String said = log == null ? "" : s.say.title + ". " + s.say.why + " Öneri: " + s.say.act;
        return WhyText.prompt(me, WhyStore.facts(c, now, s.lux), log, said);
    }
}
