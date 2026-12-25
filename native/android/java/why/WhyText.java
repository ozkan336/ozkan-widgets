package com.ozkan.widgets.why;

import java.util.List;
import java.util.Locale;

/** Ekrana çıkan her cümle. Android'e dokunmaz. Kural: sadece bilineni söyler, hep "olabilir" der. */
final class WhyText {
    private WhyText() {}

    static final Locale TR = Locale.forLanguageTag("tr");

    /** İyiyken sorulan ikinci kart; her seferinde sıradaki. */
    static final String[][] GOOD = {{"Bugün ne iyi geldi?", "Hareket ettim", "Dışarı çıktım"}, {"Kafana ne iyi geldi?", "Sevdiğim bir iş", "Bir şeyi bitirdim"}, {"Günün nasıl geçti?", "İnsanlarla", "Kendi halimde, sakin"}};
    private static final String[][] GOOD_SAYS = {{"Hareket etmek iyi gelmiş.", "Dışarı çıkmak iyi gelmiş."}, {"Kafanı sevdiğin iş açmış.", "Bir şeyi bitirmek hafifletmiş."}, {"İnsanlarla olmak iyi gelmiş.", "Sakinlik iyi gelmiş."}};

    static final class Say {
        String label = "", title = "", why = "", act = "", note = "";
        /** Kayıttaki öneri anahtarı; boşsa bir saat sonra sorulmaz. */
        String key = "";
    }

    static String span(int minutes) {
        int h = minutes / 60, m = minutes % 60;
        return h == 0 ? m + " dk" : m == 0 ? h + " sa" : h + " sa " + m + " dk";
    }

    static String number(int v) {
        return String.format(TR, "%,d", v);
    }

    private static boolean said(int[] a, String q, int side) {
        return a[WhyModel.question(q)] == side;
    }

    private static boolean seen(WhyModel.Facts f, String sign) {
        return Boolean.TRUE.equals(f.sign[WhyModel.sign(sign)]);
    }

    /** Sebebin dayanağı: önce ölçülen, yoksa kartta söylenen, ikisi de yoksa temkinli bir cümle. */
    static String because(String cause, WhyModel.Facts f, int[] a) {
        switch (cause) {
            case "uykusuz":
                if (seen(f, "uyku_kisa") && !said(a, "uyku", WhyModel.NONE)) return "Son uykun " + span(f.night.asleep) + ", alıştığından az.";
                return said(a, "uyku", WhyModel.LEFT) ? "Az uyuduğunu söyledin." : "Uykun yetmemiş olabilir.";
            case "bolunmus":
                if (seen(f, "gece_uyanik") && !said(a, "uyku", WhyModel.NONE)) return "Gece yatakta " + span(f.night.awake) + " uyanık görünüyorsun.";
                return said(a, "uyku", WhyModel.RIGHT) ? "Gece sık uyandığını söyledin." : "Uykun bölünmüş olabilir.";
            case "agir":
                return said(a, "yemek", WhyModel.LEFT) ? "Ağır ya da tatlı yediğini söyledin." : "Yediğin bastırmış olabilir.";
            case "ac":
                return said(a, "yemek", WhyModel.RIGHT) ? "Aç olduğunu söyledin." : "Yemeğin üstünden çok geçmiş olabilir.";
            case "su":
                return said(a, "icecek", WhyModel.LEFT) ? "Suyun eksik olduğunu söyledin." : "Su içmeyi atlamış olabilirsin.";
            case "kafein":
                return said(a, "icecek", WhyModel.RIGHT) ? "Kahveni ya da çayını atladığını söyledin." : "Her günkü kahveni ya da çayını atlamış olabilirsin.";
            case "oturma":
                if (seen(f, "az_adim")) return f.recentSteps < 20 ? "Son 2-3 saattir neredeyse hiç kıpırdamadın." : "Son 2-3 saatte sadece " + number(f.recentSteps) + " adım attın.";
                return said(a, "hareket", WhyModel.LEFT) ? "Son iki saat hep oturduğunu söyledin." : "Uzun süredir oturuyor olabilirsin.";
            case "yorma":
                if (seen(f, "cok_hareket")) return "Bugün " + number(f.todaySteps) + " adım attın.";
                return said(a, "hareket", WhyModel.RIGHT) ? "Bedenini yorduğunu söyledin." : "Bedenini yormuş olabilirsin.";
            case "isik":
                if (seen(f, "oda_los")) return "Bulunduğun yer loş: " + Math.round(f.lux) + " lux.";
                return said(a, "yer", WhyModel.RIGHT) ? "Bulunduğun yerin loş olduğunu söyledin." : "Az ışık alıyor olabilirsin.";
            case "havasiz":
                return said(a, "yer", WhyModel.LEFT) ? "Bulunduğun yerin havasız ya da sıcak olduğunu söyledin." : "Bulunduğun yerin havası ağırlaşmış olabilir.";
            case "soguk":
                return (said(a, "azonce", WhyModel.LEFT) ? "Soğuktan geldin" : "Soğuktan gelmiş olabilirsin") + (Double.isNaN(f.feels) ? "" : ", dışarısı " + Math.round(f.feels) + " derece hissediliyor") + ". Isınınca gevşersin.";
            case "ekran":
                return seen(f, "ekran_acik") ? "Telefonun ekranı son iki saatin çoğunda açıktı." : said(a, "ugras", WhyModel.LEFT) ? "Ekranda oyalandığını söyledin." : "Ekrana uzun bakmış olabilirsin.";
            case "odak":
                return said(a, "ugras", WhyModel.RIGHT) ? "Uzun süre bir işe odaklandığını söyledin." : "Kafanı bir işe uzun vermiş olabilirsin.";
            case "dusunce":
                return said(a, "zihin", WhyModel.LEFT) ? "Aklının bir şeye takıldığını söyledin." : "Aklında dönen bir şey olabilir.";
            case "sikinti":
                return said(a, "zihin", WhyModel.RIGHT) ? "Canının sıkıldığını söyledin, bu da böyle hissettirir." : "Sıkılmak da böyle hissettirir.";
            case "kalabalik":
                return said(a, "azonce", WhyModel.RIGHT) ? "Kalabalıktan çıktığını söyledin." : "Kalabalık ya da gürültü yormuş olabilir.";
            default:
                return "Bunu daha önce sen yazmıştın.";
        }
    }

    /** {öneri, bir saat sonra sorulur mu}. Her sebebin iki önerisi var; ikincisi ilki tutmazsa çıkar. */
    static String[] act(String cause, int variant, WhyModel.Facts f) {
        boolean a = variant == 0, late = f.hour >= 17 || f.hour < 5, dark = !f.daylight && (f.hour >= 17 || f.hour < 7);
        switch (cause) {
            case "uykusuz":
                if (late) return new String[] {a ? "Şimdi kestirme, bu gece erken yat." : "Ağır işi yarına bırak, erken yat.", ""};
                return new String[] {a ? "10-20 dakika kestir, alarm kur." : "Dışarı çık, 10 dakika yürü.", "1"};
            case "bolunmus":
                if (late) return new String[] {a ? "Bugün kahveyi bırak, bu gece erken yat." : "Ağır işi yarına bırak, erken yat.", ""};
                return new String[] {a ? "20 dakika uzan, ağır işi bugüne koyma." : "Dışarı çık, 10 dakika yürü.", "1"};
            case "agir": return new String[] {a ? "10 dakika yürü." : "Yarım saat hafif bir iş yap, geçmesini bekle.", "1"};
            case "ac": return new String[] {a ? "Önce bir şeyler ye." : "Doyuran bir şey ye, tatlıyla geçiştirme.", "1"};
            case "su": return new String[] {a ? "Bir bardak su iç." : "Su iç, sonra 5 dakika ayakta dolaş.", "1"};
            case "kafein": return f.hour >= 15 || f.hour < 5 ? new String[] {"Bu saatten sonra içme, uykunu bozar. 10 dakika yürü.", "1"} : new String[] {a ? "İçeceksen şimdi iç, 15:00'ten sonraya bırakma." : "Yarım bardak iç, 10 dakika yürü.", "1"};
            case "oturma": return new String[] {a ? "Kalk, 5 dakika yürü." : "Ayağa kalk, 5 dakika esne.", "1"};
            case "yorma": return new String[] {a ? "Bir şeyler ye, su iç, dinlen." : "20 dakika ayaklarını uzat.", "1"};
            case "isik": return dark ? new String[] {a ? "Odanın ışığını aç." : "Daha aydınlık bir odaya geç.", "1"} : new String[] {a ? "Yarım saat pencere kenarına geç." : "20 dakika dışarı çık.", "1"};
            case "havasiz": return new String[] {a ? "Pencereyi 10 dakika aç." : "10 dakika başka bir odaya geç ya da dışarı çık.", "1"};
            case "soguk": return new String[] {a ? "20 dakika dinlen, geçer." : "Üstünü hafiflet, yüzünü yıka.", "1"};
            case "ekran": return new String[] {a ? "Telefonu başka odaya koy, 10 dakika bakma." : "Gözlerini kapat, 5 dakika hiçbir şey yapma.", "1"};
            case "odak": return new String[] {a ? "15 dakika mola ver ama telefonsuz." : "Başka odaya geç, 10 dakika dolaş.", "1"};
            case "dusunce": return new String[] {a ? "Aklındakini yaz. Yapılacak bir işse ne zaman yapacağını da yaz." : "Telefonsuz 10 dakika yürü.", "1"};
            case "sikinti": return new String[] {a ? "10 dakikalık bambaşka bir şey yap." : "Bir şarkı aç, ayağa kalk.", "1"};
            case "kalabalik": return new String[] {a ? "20 dakika sessiz bir yere geç." : "Kulaklığını tak, müziksiz 10 dakika otur.", "1"};
            default: return new String[] {"Geçen sefer ne iyi geldiyse onu dene.", "1"};
        }
    }

    /** Önerinin kayıttaki adı: aynı sebebin akşam önerisi başka öneridir. */
    static String key(String cause, int variant, WhyModel.Facts f) {
        boolean later = (cause.equals("uykusuz") || cause.equals("bolunmus")) && (f.hour >= 17 || f.hour < 5) || cause.equals("kafein") && (f.hour >= 15 || f.hour < 5)
            || cause.equals("isik") && !f.daylight && (f.hour >= 17 || f.hour < 7);
        return cause + (variant == 0 ? "/a" : "/b") + (later ? "/gec" : "");
    }

    /** Sebebin altına düşen notlar: saat ve beden. Sebep göstermezler. */
    static String note(WhyModel.Facts f) {
        if (f.rhrUp > 0 && f.hrvLow) return "Dinlenik nabzın " + f.rhrUp + " yüksek, HRV'n düşük. Sebebini çıkaramam, bugün hafif geçir.";
        if (f.rhrUp > 0) return "Dinlenik nabzın her zamankinden " + f.rhrUp + " yüksek. Sebebini çıkaramam, bugün hafif geçir.";
        if (f.hrvLow) return "Gece HRV'n her zamankinden düşük. Sebebini çıkaramam, bugün hafif geçir.";
        if (f.pulseUp > 0) return "Otururken nabzın her zamankinden " + f.pulseUp + " yüksek" + (f.dayHrvLow ? ", HRV'n de düşük." : ".");
        if (f.dip) return "Bir de günün çukur saatlerindesin, hafif bir iş seç.";
        return "";
    }

    static Say tired(WhyModel.Personal me, WhyModel.Result r, WhyModel.Facts f, int[] answer, long offset) {
        Say s = new Say();
        String cause = WhyModel.keyOf(me, r.first);
        s.label = r.unsure ? "Net değil, en yakını" : r.second >= 0 ? "Şunlardan olabilir" : "Şundan olabilir";
        String name = WhyModel.name(me, r.first);
        s.title = r.second < 0 ? name : name + " ya da " + lower(WhyModel.name(me, r.second));
        s.why = because(cause, f, answer);
        if (WhyModel.seeDoctor(me.logs, f.now, offset)) {
            s.act = "Haftalardır böyle ve öneriler tutmuyor. Bu artık widget işi değil, bir doktora görün.";
            return s;
        }
        if (r.first >= WhyModel.C) {
            String help = me.own.get(r.first - WhyModel.C).help;
            s.act = help.isEmpty() ? "Geçen sefer ne iyi geldiyse onu dene." : help;
            s.key = cause + "/a";
        } else {
            int v = WhyModel.choose(me.logs, new String[] {key(cause, 0, f), key(cause, 1, f)});
            String[] act = act(cause, v, f);
            s.act = act[0];
            if (!act[1].isEmpty()) s.key = key(cause, v, f);
        }
        int[] card = WhyModel.card(r.first), same = WhyModel.compare(me.logs, card);
        s.note = same == null ? note(f) : compared(card, same);
        return s;
    }

    /** "Son iki saatte: hep oturdum" dediğin 12 seferin 7'sinde iyiydin. */
    static String compared(int[] card, int[] same) {
        String[] t = WhyTables.TEXT[card[0]];
        String head = "\"" + t[1 + card[1]] + "\" dediğin " + same[0] + " seferin " + same[1] + " tanesinde iyiydin";
        return head + (same[1] * 2 >= same[0] ? ", tek başına seni yormuyor olabilir." : same[1] * 10 <= same[0] * 3 ? ", üstünde durmaya değer." : ".");
    }

    /** Kart gerektirmeyen iki durum; değilse null. */
    static Say plain(WhyModel.Facts f) {
        Say s = new Say();
        if (f.justWoke) {
            s.label = "Yeni kalktın";
            s.title = "Uyanma mahmurluğu";
            s.why = "Kalkalı " + Math.max(1, (int) Math.round(f.awake * 60)) + " dakika olmuş.";
            s.act = "Perdeyi aç, yarım saat bekle.";
            s.key = "mahmur/a";
            return s;
        }
        if (f.bedtime) {
            s.label = "Bu normal";
            s.title = "Yatma vaktin gelmiş";
            s.why = (int) f.awake + " saattir ayaktasın.";
            s.act = "Zorlama, yat.";
            return s;
        }
        return null;
    }

    /** sharedAnswer: ortak sorunun cevabı. pair, side: ikinci kart; side NONE ya da -1 ise yok. */
    static Say good(WhyModel.Personal me, WhyModel.Facts f, int question, int sharedAnswer, int pair, int side) {
        Say s = new Say();
        s.label = "Not aldım";
        s.title = "İyisin";
        String helped = side == WhyModel.LEFT || side == WhyModel.RIGHT ? GOOD_SAYS[pair][side] : "";
        String slept = f.night != null && f.sign[WhyModel.sign("uyku_kisa")] == Boolean.FALSE && f.night.asleep >= f.usualSleep ? "Dün " + span(f.night.asleep) + " uyudun." : "";
        s.why = helped.isEmpty() ? slept : slept.isEmpty() ? helped : helped + " " + slept;
        if (sharedAnswer == WhyModel.LEFT || sharedAnswer == WhyModel.RIGHT) {
            int[] card = {question, sharedAnswer}, same = WhyModel.compare(me.logs, card);
            s.act = same != null ? compared(card, same) : "\"" + WhyTables.TEXT[question][1 + sharedAnswer] + "\" dedin ama iyisin. Yorgunken bunu hatırlayacağım.";
        } else s.act = "Yorgun olduğunda bugünle kıyaslayacağım.";
        return s;
    }

    static String lower(String name) {
        return name.isEmpty() ? name : name.substring(0, 1).toLowerCase(TR) + name.substring(1);
    }

    /** "Claude'a sor" mesajı. Sadece Özkan düğmeye basınca oluşur, göndermek de ona kalır. */
    static String prompt(WhyModel.Personal me, WhyModel.Facts f, WhyModel.Log log, String said) {
        StringBuilder b = new StringBuilder("Telefonumdaki \"Yorgun musun?\" widget'ı neden yorgun olduğumu bulmaya çalıştı. Verilere ve cevaplarıma bakıp sen ne düşünüyorsun? Kısa yaz: en olası sebep, neden öyle düşündüğün, şimdi yapacağım tek şey. Emin değilsen bana bir soru sor.\n\nSaat ")
            .append(String.format(Locale.ROOT, "%02d:00", f.hour)).append(" civarı.\n");
        if (f.night != null) {
            b.append("Uyku: ").append(span(f.night.asleep)).append(", yatakta uyanık ").append(span(f.night.awake));
            if (f.usualSleep > 0) b.append(", genelde ").append(span(f.usualSleep));
            b.append(". ").append(String.format(TR, "%.0f", f.awake)).append(" saattir ayaktayım.\n");
        } else b.append("Dün gecenin uyku verisi yok.\n");
        if (f.todaySteps >= 0) b.append("Adım: bugün ").append(number(f.todaySteps)).append(", son 2-3 saat ").append(number(f.recentSteps)).append(".\n");
        if (f.lux >= 0) b.append("Bulunduğum yerin ışığı: ").append(Math.round(f.lux)).append(" lux.\n");
        if (!Double.isNaN(f.feels)) b.append("Dışarısı: ").append(Math.round(f.feels)).append(" derece hissediliyor, ").append(f.daylight ? "aydınlık" : "karanlık").append(".\n");
        if (f.screenOn >= 0) b.append("Telefon ekranı son iki saatte ").append(f.screenOn).append(" yoklamada açıktı (15 dakikada bir bakılıyor).\n");
        String body = note(f);
        if (!body.isEmpty()) b.append("Not: ").append(body).append('\n');
        if (log != null) {
            StringBuilder cards = new StringBuilder();
            for (int q = 0; q < WhyModel.Q; q++) {
                if (log.answer[q] < 0) continue;
                String[] t = WhyTables.TEXT[q];
                cards.append("- ").append(t[0]).append(' ').append(log.answer[q] == WhyModel.NONE ? "İkisi de değil (" + t[1] + " / " + t[2] + ")" : t[1 + log.answer[q]]).append('\n');
            }
            if (cards.length() > 0) b.append("\nCevaplarım:\n").append(cards);
        }
        if (!said.isEmpty()) b.append("\nWidget'ın dediği: ").append(said).append('\n');
        String past = history(me.logs, f.now);
        if (!past.isEmpty()) b.append(past);
        return b.toString().trim();
    }

    private static String history(List<WhyModel.Log> logs, long now) {
        int tired = 0, good = 0;
        java.util.Map<String, Integer> causes = new java.util.TreeMap<>();
        for (WhyModel.Log l : logs) {
            if (now - l.at > 14 * WhyModel.DAY) continue;
            if (!l.tired) good++;
            else {
                tired++;
                String c = l.truth.isEmpty() ? l.cause : l.truth;
                int i = WhyModel.cause(c);
                if (i >= 0) causes.merge(lower(WhyTables.NAME[i]), 1, Integer::sum);
            }
        }
        if (tired + good < 4) return "";
        String top = "";
        int most = 0;
        for (java.util.Map.Entry<String, Integer> e : causes.entrySet()) if (e.getValue() > most) {
            most = e.getValue();
            top = e.getKey();
        }
        return "\nSon 14 gün: " + tired + " kez yorgunum, " + good + " kez iyiyim dedim." + (most > 1 ? " En sık çıkan: " + top + " (" + most + ")." : "") + "\n";
    }
}
