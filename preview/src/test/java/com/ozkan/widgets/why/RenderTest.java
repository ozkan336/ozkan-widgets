package com.ozkan.widgets.why;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.*;
import android.text.Layout;
import android.util.SizeF;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RenderTest {
    static final long T = LocalDate.of(2026, 12, 23).toEpochDay();
    static final int[][] CELLS = {{130, 60}, {179, 90}, {250, 60}, {374, 90}, {130, 110}, {179, 125}, {130, 160}, {179, 204}, {200, 180},
        {250, 100}, {374, 130}, {250, 160}, {340, 185}, {346, 181}, {374, 204}, {130, 280}, {179, 419}, {250, 280}, {374, 419}, {412, 560}};

    static WhyFlow.View cards(String label, String q, String a, String b, String none, boolean back) {
        WhyFlow.View v = new WhyFlow.View(); v.cards = true; v.label = label; v.question = q; v.left = a; v.right = b; v.none = none; v.back = back; v.token = "t"; v.start = none.isEmpty(); return v;
    }
    static WhyFlow.View say(String label, String title, String why, String act, String note, boolean tired) {
        WhyFlow.View v = new WhyFlow.View(); v.say = new WhyText.Say(); v.say.label = label; v.say.title = title; v.say.why = why; v.say.act = act; v.say.note = note; v.tired = tired; v.token = "t"; return v;
    }
    static WhyFlow.View state(String n) {
        switch (n) {
            case "basla": return cards("Şu an", "Yorgun musun?", "Yorgunum", "İyiyim", "", false);
            case "yemek": return cards("3. kart", "Yemekte hangisi var?", "Ağır ya da tatlı yedim", "Karnım aç", "İkisi de değil", true);
            case "ortam": return cards("4. kart", "Bulunduğun yer nasıl?", "Havasız ya da sıcak", "Loş, karanlık", "İkisi de değil", true);
            case "sonra": return cards("Bunu denedin mi?", "Aklındakini yaz. Yapılacak bir işse ne zaman yapacağını da yaz.", "İyi geldi", "Değişmedi", "Denemedim", false);
            case "kisa": return say("Şundan olabilir", "Uzun oturmak", "Son 2-3 saatte sadece 120 adım attın.", "Kalk, 5 dakika yürü.", "Bir de günün çukur saatlerindesin, hafif bir iş seç.", true);
            case "uzun": return say("Şunlardan olabilir", "Soğuktan sıcağa girmek ya da havasız ya da sıcak ortam", "Soğuktan gelmiş olabilirsin, dışarısı -13 derece hissediliyor. Isınınca gevşersin.", "Aklındakini yaz. Yapılacak bir işse ne zaman yapacağını da yaz.", "Dinlenik nabzın 12 yüksek, HRV'n düşük. Sebebini çıkaramam, bugün hafif geçir.", true);
            case "doktor": return say("Şunlardan olabilir", "Kısa uyku ya da loş ortam", "Son uykun 5 sa 10 dk, alıştığından az.", "Haftalardır böyle ve öneriler tutmuyor. Bu artık widget işi değil, bir doktora görün.", "", true);
            default: return say("Not aldım", "İyisin", "İnsanlarla olmak iyi gelmiş. Dün 7 sa 50 dk uyudun.", "\"Ağır ya da tatlı yedim\" dedin ama iyisin. Yorgunken bunu hatırlayacağım.", "", false);
        }
    }

    int problems = 0;

    View render(Context c, WhyFlow.View s, int w, int h, String name) throws Exception {
        Map<SizeF, RemoteViews> map = new HashMap<>();
        for (int i = 0; i < WhyWidgetProvider.FROM.length; i++) map.put(new SizeF(WhyWidgetProvider.FROM[i][0], WhyWidgetProvider.FROM[i][1]), WhyWidgetProvider.build(c, i, s));
        RemoteViews all = new RemoteViews(map);
        java.lang.reflect.Method pick = RemoteViews.class.getMethod("getRemoteViewsToApply", Context.class, SizeF.class);
        RemoteViews rv = (RemoteViews) pick.invoke(all, c, new SizeF(w, h));
        float d = c.getResources().getDisplayMetrics().density;
        FrameLayout host = new FrameLayout(c);
        View v = rv.apply(c, host);
        host.addView(v, new FrameLayout.LayoutParams(-1, -1));
        int W = Math.round(w * d), H = Math.round(h * d);
        for (int k = 0; k < 2; k++) {
            host.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
            host.layout(0, 0, W, H);
        }
        check(v, name + " " + c.getResources().getResourceEntryName(rv.getLayoutId()), c);
        return host;
    }

    void check(View v, String name, Context c) {
        if (v.getVisibility() != View.VISIBLE || v.getHeight() == 0) return;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) check(((ViewGroup) v).getChildAt(i), name, c);
        if (v.getVisibility() != View.VISIBLE) return;
        if (!(v instanceof TextView) || ((TextView) v).getText().length() == 0) return;
        TextView t = (TextView) v;
        Layout l = t.getLayout();
        String id = c.getResources().getResourceEntryName(v.getId()) + " \"" + t.getText() + "\"";
        float sp = t.getTextSize() / (c.getResources().getDisplayMetrics().density);
        if (l == null) { bad(name, id + " cizilmedi"); return; }
        int room = t.getWidth() - t.getPaddingLeft() - t.getPaddingRight();
        if (over(l, room)) bad(name, id + " genislik " + l.getLineWidth(0) + " > " + room);
        if (l.getHeight() > t.getHeight() + 1) bad(name, id + " yukseklik " + l.getHeight() + " > " + t.getHeight());
        if (sp < 11) bad(name, id + " kucuk yazi " + sp);
    }

    static boolean over(Layout l, int room) {
        int text = l.getText().length();
        if (l.getLineEnd(l.getLineCount() - 1) < text) return true;
        for (int i = 0; i < l.getLineCount(); i++) {
            if (l.getEllipsisCount(i) > 0 || l.getLineWidth(i) > room + 1) return true;
            int e = l.getLineEnd(i); // kelime ortasından bölünme
            if (e < text && Character.isLetter(l.getText().charAt(e - 1)) && Character.isLetter(l.getText().charAt(e))) return true;
        }
        return false;
    }

    void bad(String name, String what) { problems++; System.out.println("SORUN " + name + ": " + what); }

    static Context context(float font, boolean night) {
        Configuration k = new Configuration(RuntimeEnvironment.getApplication().getResources().getConfiguration());
        k.fontScale = font;
        k.uiMode = (k.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | (night ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
        k.setLocale(Locale.forLanguageTag("tr-TR"));
        return new ContextThemeWrapper(RuntimeEnvironment.getApplication().createConfigurationContext(k), android.R.style.Theme_DeviceDefault);
    }

    void sheet(String file, String state, float font, boolean night) throws Exception {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Istanbul"));
        Context c = context(font, night);
        int W = 1500 * 2, x = 24, y = 24, row = 0;
        Bitmap b = Bitmap.createBitmap(W, 2400 * 2, Bitmap.Config.ARGB_8888);
        Canvas g = new Canvas(b);
        g.drawColor(0xFF3A4652);
        Paint p = new Paint(1); p.setColor(-1); p.setTextSize(22);
        for (int[] cell : CELLS) {
            View v = render(c, state(state), cell[0], cell[1], file + " " + cell[0] + "x" + cell[1]);
            if (x + v.getWidth() + 24 > W) { x = 24; y += row + 60; row = 0; }
            g.drawText(cell[0] + "x" + cell[1], x, y + 18, p);
            g.save(); g.translate(x, y + 28); g.clipRect(0, 0, v.getWidth(), v.getHeight()); v.draw(g); g.restore();
            x += v.getWidth() + 32; row = Math.max(row, v.getHeight());
        }
        save(Bitmap.createBitmap(b, 0, 0, W, Math.min(b.getHeight(), y + row + 60)), file);
    }

    static void save(Bitmap b, String file) throws Exception {
        File f = new File(System.getProperty("shots"), file + ".png");
        f.getParentFile().mkdirs();
        try (OutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    @Test public void sheets() throws Exception {
        int n = 1;
        for (String k : new String[] {"basla", "yemek", "ortam", "sonra", "kisa", "uzun", "doktor", "iyi"}) sheet(n++ + "-" + k, k, 1f, false);
        sheet("9-yemek-gece-buyuk", "yemek", 1.3f, true); sheet("9-kisa-gece-buyuk", "kisa", 1.3f, true); sheet("9-uzun-buyuk", "uzun", 1.15f, false);
        System.out.println("SORUN SAYISI " + problems);
    }

    static final long H = WhyModel.HOUR, M = WhyModel.MIN;
    static WhyFlow.View v(Context c, long t) { return WhyFlow.view(c, t); }

    @Test public void flow() {
        Context c = RuntimeEnvironment.getApplication();
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Istanbul"));
        long t = LocalDate.of(2026, 12, 26).toEpochDay() * WhyModel.DAY + 12 * H; // 15:00 yerel
        assertTrue(v(c, t).start);
        String first = v(c, t).token;
        assertFalse(WhyFlow.tap(c, first, WhyModel.NONE, -1, t)); // başlangıçta "ikisi de değil" yok
        assertTrue(WhyFlow.tap(c, first, WhyModel.LEFT, 40, t));
        assertFalse("çift dokunuş", WhyFlow.tap(c, first, WhyModel.LEFT, -1, t + 100));
        assertEquals("1. kart", v(c, t).label);
        String q1 = v(c, t).question;
        WhyFlow.tap(c, v(c, t).token, WhyModel.NONE, -1, t + 1000);
        assertEquals("2. kart", v(c, t + 1000).label);
        WhyFlow.tap(c, v(c, t + 1000).token, WhyFlow.BACK, -1, t + 2000);
        assertEquals(q1, v(c, t + 2000).question); assertEquals("1. kart", v(c, t + 2000).label);
        int cards = 0;
        long k = t + 3000;
        while (v(c, k).cards) { assertTrue(++cards <= 5); WhyFlow.tap(c, v(c, k).token, cards == 1 ? WhyModel.LEFT : WhyModel.NONE, -1, k); k += 1000; }
        WhyFlow.View s = v(c, k);
        assertTrue(s.tired); assertFalse(s.say.title.isEmpty()); assertFalse(s.say.act.isEmpty());
        List<WhyModel.Log> logs = WhyStore.personal(c).logs;
        assertEquals(1, logs.size()); assertEquals(cards, WhyModel.asked(logs.get(0).answer)); assertEquals(s.log, logs.get(0).at);
        assertTrue(WhyFlow.prompt(c, k).contains("Cevaplarım")); assertTrue(WhyFlow.prompt(c, k).length() < 2500);
        // bir saat sonra
        assertFalse(v(c, s.log + 59 * M).cards);
        WhyFlow.View f = v(c, s.log + 61 * M);
        assertTrue(f.follow); assertEquals("Denemedim", f.none);
        assertFalse("eski çizim", WhyFlow.tap(c, s.token, WhyModel.LEFT, -1, s.log + 61 * M));
        assertTrue(WhyFlow.tap(c, f.token, WhyModel.LEFT, -1, s.log + 61 * M));
        assertEquals(1, WhyStore.personal(c).logs.get(0).outcome);
        assertTrue(v(c, s.log + 61 * M).start);
        // yarım kalan kart
        k = t + 5 * H; WhyFlow.tap(c, null, WhyModel.LEFT, -1, k); assertFalse(v(c, k + 19 * M).start); assertTrue(v(c, k + 21 * M).start);
        // iyiyim: iki kart, not
        k += H; WhyFlow.tap(c, null, WhyModel.RIGHT, -1, k); String shared = v(c, k).question;
        WhyFlow.tap(c, null, WhyModel.LEFT, -1, k); assertEquals("Son kart", v(c, k).label);
        WhyFlow.tap(c, null, WhyFlow.BACK, -1, k); assertEquals(shared, v(c, k).question);
        WhyFlow.tap(c, null, WhyModel.LEFT, -1, k); WhyFlow.tap(c, null, WhyModel.RIGHT, -1, k);
        assertEquals("İyisin", v(c, k).say.title); assertFalse(v(c, k).tired); assertEquals(2, WhyStore.personal(c).logs.size()); assertFalse(WhyStore.personal(c).logs.get(1).tired);
        assertFalse(v(c, k + H).start); assertTrue(v(c, k + 3 * H).start);
        // yatma vakti: kart sormaz, sonradan da sormaz
        long today = LocalDate.of(2026, 12, 26).toEpochDay();
        StringBuilder b = new StringBuilder(), days = new StringBuilder(";");
        for (long d = today - 13; d <= today; d++) { b.append(d).append(":470:420:35;"); days.append(d).append(';'); }
        c.getSharedPreferences("sleep_widget", 0).edit().putString("nights", b.toString()).putString("fitbit_days", days.toString()).commit();
        k = today * WhyModel.DAY + 20 * H + 30 * M; // 23:30, 07:00'de kalktı
        WhyFlow.tap(c, null, WhyFlow.AGAIN, -1, k); WhyFlow.tap(c, null, WhyModel.LEFT, -1, k);
        assertEquals("Yatma vaktin gelmiş", v(c, k).say.title); assertFalse(v(c, k + 61 * M).cards); assertTrue(v(c, k + 3 * H).start);
        // Fitbit'ten olmayan gece sayılmaz
        c.getSharedPreferences("sleep_widget", 0).edit().putString("fitbit_days", ";").commit();
        assertTrue(WhyStore.inputs(c, k, -1).nights.isEmpty());
    }

    @Test public void store() {
        Context c = RuntimeEnvironment.getApplication();
        WhyModel.Log l = new WhyModel.Log(); l.at = 5; l.tired = true; l.answer[2] = 1; l.cause = "ac"; WhyStore.add(c, l);
        assertEquals("ac", WhyStore.own(c, "  aÇLIK ", ""));
        assertEquals("+1", WhyStore.own(c, "uzun   yol", "sıcak duş")); assertEquals("+1", WhyStore.own(c, "Uzun Yol", "")); assertEquals("Uzun yol", WhyStore.personal(c).own.get(0).name); assertEquals("Sıcak duş", WhyStore.personal(c).own.get(0).help);
        assertNull(WhyStore.own(c, "  ", "x"));
        WhyStore.change(c, 5, x -> x.truth = "+1"); assertEquals("+1", WhyStore.personal(c).logs.get(0).truth); assertEquals(1, WhyStore.personal(c).logs.get(0).answer[2]); assertEquals(-1, WhyStore.personal(c).logs.get(0).answer[1]);
        WhyStore.forget(c, "+1"); assertTrue(WhyStore.personal(c).own.isEmpty()); assertEquals("", WhyStore.personal(c).logs.get(0).truth);
        for (int i = 0; i < 25; i++) WhyStore.own(c, "s" + i, ""); assertEquals(WhyStore.OWN_MAX, WhyStore.personal(c).own.size());
        WhyStore.remove(c, 5); assertTrue(WhyStore.personal(c).logs.isEmpty());
        // bugün Huawei ölçmediyse Fitbit kendi serisiyle kıyaslanır
        WhyStore.prefs(c).edit().putString("rhr_h", "99:60;").putString("rhr_f", "99:50;100:52;").commit();
        WhyModel.Inputs in = WhyStore.inputs(c, 100 * WhyModel.DAY + H, -1); assertEquals(50, in.rhr.get(99L), 0.01);
        c.getSharedPreferences("energy_widget", 0).edit().putString("ratings", "x").commit(); WhyStore.dropEnergy(c);
        assertFalse(c.getSharedPreferences("energy_widget", 0).contains("ratings"));
    }
}
