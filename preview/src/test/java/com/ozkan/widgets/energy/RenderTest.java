package com.ozkan.widgets.energy;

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

    static final long OFF = 3 * EnergyModel.HOUR;
    static EnergyModel.Forecast state(String n) {
        EnergyModel.Inputs in = new EnergyModel.Inputs();
        in.offset = OFF; in.debt = 560;
        double hour = n.equals("gece") ? 23.4 : n.equals("sabah") ? 9.6 : 14.4;
        in.now = T * EnergyModel.DAY - OFF + (long) (hour * EnergyModel.HOUR);
        if (n.equals("izin")) return EnergyModel.forecast(in);
        Random r = new Random(4);
        for (int d = n.equals("bekliyor") ? 1 : 0; d < 14; d++) in.nights.put(T - d, new EnergyModel.Night(380 + r.nextInt(120), 500 + r.nextInt(70), 25));
        for (int d = 0; d < 30; d++) { in.hrv.put(T - d, Math.log(40 + r.nextInt(20))); in.rhr.put(T - d, 57.0 + r.nextInt(6)); }
        for (long h = in.now / EnergyModel.HOUR - 330; h <= in.now / EnergyModel.HOUR + 40; h++) {
            long c = Math.floorMod(h + 3, 24);
            in.weather.put(h, new double[] {4, 1010 + h % 9, c > 8 && c < 17 ? 280 : 0});
            if (h <= in.now / EnergyModel.HOUR) in.hours.put(h, new int[] {c > 8 ? 74 + r.nextInt(12) : 56, c > 8 ? r.nextInt(900) : 0});
        }
        int count = n.equals("bitti") ? 60 : n.equals("izin") ? 0 : 4;
        for (int i = 1; i <= count; i++) {
            double[] f = new double[EnergyModel.K]; f[0] = 1; f[EnergyModel.DIP] = r.nextGaussian() * 3; f[EnergyModel.PHASE] = r.nextGaussian() * 5;
            in.ratings.add(new EnergyModel.Rating(in.now - (long) ((i - 0.98) * 5 * EnergyModel.HOUR), 1 + r.nextInt(5), 60, 60, f));
        }
        Collections.reverse(in.ratings);
        return EnergyModel.forecast(in);
    }

    int problems = 0;

    View render(Context c, EnergyModel.Forecast s, int w, int h, String name) throws Exception {
        Map<SizeF, RemoteViews> map = new HashMap<>();
        for (int i = 0; i < EnergyWidgetProvider.LAYOUT.length; i++) map.put(new SizeF(EnergyWidgetProvider.FROM[i][0], EnergyWidgetProvider.FROM[i][1]), EnergyWidgetProvider.build(c, i, s));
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
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) check(((ViewGroup) v).getChildAt(i), name, c);
        if (!(v instanceof TextView) || ((TextView) v).getText().length() == 0) return;
        TextView t = (TextView) v;
        Layout l = t.getLayout();
        String id = c.getResources().getResourceEntryName(v.getId()) + " \"" + t.getText() + "\"";
        float sp = t.getTextSize() / (c.getResources().getDisplayMetrics().density);
        if (l == null) { bad(name, id + " cizilmedi"); return; }
        int room = t.getWidth() - t.getPaddingLeft() - t.getPaddingRight();
        if (l.getLineCount() > 1 || l.getEllipsisCount(0) > 0 || l.getLineWidth(0) > room + 1) bad(name, id + " genislik " + l.getLineWidth(0) + " > " + room);
        if (l.getHeight() > t.getHeight() + 1) bad(name, id + " yukseklik " + l.getHeight() + " > " + t.getHeight());
        if (sp < 11 && !id.startsWith("energy_hour")) bad(name, id + " kucuk yazi " + sp);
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
        if (!state.equals("izin")) Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(EnergyHealth.BODY);
        else Shadows.shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(EnergyHealth.BODY);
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
        sheet("1-normal", "normal", 1f, false);
        sheet("2-normal-gece-buyukyazi", "normal", 1.3f, true);
        sheet("3-sabah", "sabah", 1f, false);
        sheet("4-gece", "gece", 1.15f, false);
        sheet("5-bekliyor", "bekliyor", 1f, false);
        sheet("6-izin", "izin", 1f, false);
        System.out.println("SORUN SAYISI " + problems);
    }

    @Test public void taps() {
        Context c = RuntimeEnvironment.getApplication();
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Istanbul"));
        long M = EnergyModel.MIN, now = T * EnergyModel.DAY + 12 * EnergyModel.HOUR; // 15:00 yerel
        // v1.0.9'dan geçiş: kullanılmış hazır etiketler kalır
        EnergyStore.prefs(c).edit().putString("events", (now / M - 90) + "|spor|" + (now / M - 15) + "\n" + (now / M - 60) + "|kafein|0\n").commit();
        assertEquals(2, EnergyStore.tags(c).size());
        assertEquals("Spor", EnergyStore.tags(c).get(0).name);
        assertEquals(2, EnergyStore.events(c).size());
        assertTrue(EnergyStore.events(c).get(0).timed); assertFalse(EnergyStore.events(c).get(1).timed);
        EnergyStore.saveEvents(c, new ArrayList<>());
        EnergyStore.Tag spor = EnergyStore.add(c, "  sPOR ", true), kahve = EnergyStore.add(c, "ılık | kahve", false);
        assertEquals(0, spor.id); assertEquals("Ilık kahve", kahve.name); assertEquals(3, EnergyStore.tags(c).size());
        assertNull(EnergyStore.add(c, "  ", true));
        assertEquals("Spor başladı, bitince yine bas", EnergyStore.tap(c, spor, now));
        assertEquals("Spor silindi", EnergyStore.tap(c, spor, now + 2 * M));
        EnergyStore.tap(c, spor, now);
        assertTrue(EnergyStore.active(EnergyStore.events(c), 0, now + 60 * M));
        assertEquals("Spor bitti, 1 sa 12 dk. Enerjini de ver", EnergyStore.tap(c, spor, now + 72 * M));
        assertEquals("Spor sürüyor", EnergyStore.tap(c, spor, now + 73 * M));
        assertFalse(EnergyStore.active(EnergyStore.events(c), 0, now + 301 * M));
        assertEquals("Ilık kahve kaydedildi", EnergyStore.tap(c, kahve, now));
        assertEquals("Ilık kahve silindi", EnergyStore.tap(c, kahve, now + 14 * M));
        EnergyStore.tap(c, kahve, now); EnergyStore.tap(c, kahve, now + 16 * M);
        assertEquals(3, EnergyStore.events(c).size());
        assertFalse(EnergyStore.rename(c, kahve, "spor")); assertTrue(EnergyStore.rename(c, kahve, "filtre")); assertEquals("Filtre", EnergyStore.tagName(c, kahve.id));
        EnergyStore.delete(c, spor);
        assertEquals(2, EnergyStore.events(c).size()); assertEquals(0, EnergyStore.add(c, "Duş", false).id);
        for (int i = 0; i < 40; i++) EnergyStore.add(c, "t" + i, false);
        assertEquals(EnergyModel.TAGS, EnergyStore.tags(c).size());
        EnergyModel.Event e = new EnergyModel.Event(0, true, now, 0);
        assertEquals(now - 90 * M, EnergyActivity.moved(e, true, 13, 30, now).start);
        assertEquals(now - 60 * M, EnergyActivity.moved(new EnergyModel.Event(0, true, now - 120 * M, 0), false, 14, 0, now).end);
        assertNull(EnergyActivity.moved(new EnergyModel.Event(0, true, now - 120 * M, 0), false, 15, 30, now));
        assertNull(EnergyActivity.moved(new EnergyModel.Event(0, true, now - 120 * M, now - 90 * M), true, 14, 0, now));
        // sorma saati
        long w = now - 6 * EnergyModel.HOUR;
        assertTrue(EnergyAsk.due(now, w, 15, 0, 0));
        assertFalse(EnergyAsk.due(now, w, 15, now - 60 * M, 0));
        assertFalse(EnergyAsk.due(now, w, 15, 0, now - 60 * M));
        assertFalse(EnergyAsk.due(now, w, 0, 0, 0));
        assertFalse(EnergyAsk.due(now, now - 4 * EnergyModel.HOUR, 15, 0, 0));
    }

    @Test public void window() {
        Context c = RuntimeEnvironment.getApplication();
        com.ozkan.widgets.sleep.SleepBridge.canRead(c);
        long today = java.time.LocalDate.now().toEpochDay();
        StringBuilder b = new StringBuilder();
        for (long d = today - 13; d <= today; d++) b.append(d).append(":420:1:25;");
        c.getSharedPreferences("sleep_widget", 0).edit().putString("nights", b.toString()).commit();
        assertEquals(Boolean.TRUE, EnergyStore.rate(c, 3));
        assertEquals(Boolean.TRUE, EnergyStore.rate(c, 4));
        assertEquals(1, EnergyStore.ratings(c).size()); assertEquals(4, EnergyStore.ratings(c).get(0).value);
        // aynı puan 16 dakika eskiyse yenisi üstüne yazmaz
        String raw = EnergyStore.prefs(c).getString("ratings", ""); long m = Long.parseLong(raw.substring(0, raw.indexOf('|')));
        EnergyStore.prefs(c).edit().putString("ratings", (m - 16) + raw.substring(raw.indexOf('|'))).commit();
        assertEquals(Boolean.TRUE, EnergyStore.rate(c, 2));
        assertEquals(2, EnergyStore.ratings(c).size());
    }
}
