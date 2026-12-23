package com.ozkan.widgets.sleep;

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
        {250, 100}, {374, 130}, {250, 160}, {340, 185}, {374, 204}, {130, 280}, {179, 419}, {250, 280}, {374, 419}, {412, 560}};

    static Map<Long, SleepStore.Night> nights(int first, int... m) {
        Map<Long, SleepStore.Night> o = new TreeMap<>();
        for (int i = 0; i < m.length; i++) if (m[i] > 0) o.put(T - first - i, new SleepStore.Night(m[i], 540 + (i * 37) % 90, 25));
        return o;
    }

    static SleepStore.Summary state(String n) {
        int[] usual = {400, 445, 372, 500, 418, 350, 465, 540, 430, 395, 480, 410, 455, 360};
        switch (n) {
            case "normal": return SleepStore.summarize(SleepStore.OK, 480, nights(0, usual), T);
            case "agir": return SleepStore.summarize(SleepStore.OK, 525, nights(0, 338, 372, 401, 377, 361, 339, 404, 388, 397, 341, 362, 379, 401, 388), T);
            case "eksik": return SleepStore.summarize(SleepStore.OK, 480, nights(1, 0, 445, 0, 0, 418, 350), T);
            case "bekliyor": return SleepStore.summarize(SleepStore.OK, 480, nights(1, usual), T);
            case "bitti": return SleepStore.summarize(SleepStore.OK, 420, nights(0, 500, 520, 480, 470, 505, 490), T);
            case "izin": return SleepStore.summarize(SleepStore.NO_PERMISSION, 480, new TreeMap<>(), T);
            default: return SleepStore.summarize(SleepStore.OK, 480, new TreeMap<>(), T);
        }
    }

    int problems = 0;

    View render(Context c, SleepStore.Summary s, int w, int h, String name) throws Exception {
        Map<SizeF, RemoteViews> map = new HashMap<>();
        for (int i = 0; i < SleepWidgetProvider.LAYOUT.length; i++) map.put(new SizeF(SleepWidgetProvider.FROM[i][0], SleepWidgetProvider.FROM[i][1]), SleepWidgetProvider.build(c, i, s));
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
        if (sp < 11 && !id.startsWith("sleep_day")) bad(name, id + " kucuk yazi " + sp);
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
        sheet("3-agir", "agir", 1.15f, false);
        sheet("4-eksik", "eksik", 1f, false);
        sheet("5-bekliyor", "bekliyor", 1f, true);
        sheet("6-izin", "izin", 1f, false);
        sheet("7-veriyok", "veriyok", 1.3f, false);
        sheet("8-bitti", "bitti", 1f, false);
        System.out.println("SORUN SAYISI " + problems);
    }

    @Test public void screen() throws Exception {
        Map<Long, SleepStore.Night> n = new TreeMap<>();
        long today = LocalDate.now().toEpochDay();
        for (Map.Entry<Long, SleepStore.Night> e : nights(0, 400, 445, 372, 500, 0, 350, 465, 540, 430, 395, 480, 410, 455, 360).entrySet()) n.put(e.getKey() - T + today, e.getValue());
        SleepStore.save(RuntimeEnvironment.getApplication(), SleepStore.OK, n);
        for (boolean grant : new boolean[] {false, true}) {
            if (grant) {
                Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(SleepHealth.READ_SLEEP, SleepHealth.READ_BACKGROUND);
                SleepStore.save(RuntimeEnvironment.getApplication(), SleepStore.OK, n);
            }
            try {
                SleepActivity a = Robolectric.buildActivity(SleepActivity.class).setup().get();
                View v = a.getWindow().getDecorView();
                Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
                v.draw(new Canvas(b));
                save(b, "9-ekran-" + (grant ? "izinli" : "izinsiz"));
            } catch (Throwable e) { e.printStackTrace(System.out); }
        }
    }

    @Test public void math() {
        Integer[] flat = new Integer[14]; Arrays.fill(flat, 420);
        assertEquals(14 * 60, SleepStore.debt(flat, 480), 1);
        Integer[] more = new Integer[14]; Arrays.fill(more, 500);
        assertEquals(0, SleepStore.debt(more, 480));
        Integer[] few = new Integer[14]; few[1] = 420; few[2] = 420;
        assertEquals(120, SleepStore.debt(few, 480), 1);
        Integer[] last = new Integer[14]; Arrays.fill(last, 480); last[0] = 420;
        assertEquals(126, SleepStore.debt(last, 480), 3); // 14 x %15 x 60
        ZoneId z = ZoneId.of("Europe/Istanbul");
        Instant bed = LocalDateTime.of(2026, 12, 23, 1, 0).atZone(z).toInstant();
        List<SleepHealth.Session> s = new ArrayList<>();
        s.add(new SleepHealth.Session("com.huawei.health", bed, bed.plusSeconds(9 * 3600), 520));
        s.add(new SleepHealth.Session("com.fitbit.FitbitMobile", bed, bed.plusSeconds(8 * 3600), 440));
        s.add(new SleepHealth.Session("com.fitbit.FitbitMobile", bed.plusSeconds(13 * 3600), bed.plusSeconds(14 * 3600), 50));
        s.add(new SleepHealth.Session("com.fitbit.FitbitMobile", bed.minusSeconds(10 * 3600), bed.minusSeconds(9 * 3600), 50)); // sadece şekerleme: gece sayılmaz
        Map<Long, SleepStore.Night> n = SleepHealth.nightsOf(s, z);
        assertEquals(1, n.size());
        assertEquals(490, n.get(T).asleep);
        assertEquals(9 * 60, n.get(T).wake);
        assertEquals(40, n.get(T).awake);
    }
}
