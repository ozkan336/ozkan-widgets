package com.ozkan.widgets.wave;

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
    static final int[][] CELLS = {{315, 165}, {130, 60}, {179, 90}, {250, 60}, {374, 90}, {130, 110}, {179, 125}, {130, 160}, {179, 204}, {250, 100}, {374, 130}, {250, 170}, {346, 181}, {374, 204}, {130, 310}, {179, 419}, {250, 340}, {374, 419}, {412, 560}};
    static long NOW;
    static final long D = LocalDate.of(2026, 12, 25).toEpochDay();
    static final int OFF = 3 * 3600000;
    int problems = 0;

    static WaveModel.Wave state(double hour, int wake, int asleep, boolean today) {
        NOW = D * WaveModel.DAY - OFF + (long) (hour * 3600000);
        List<WaveModel.Night> l = new ArrayList<>();
        if (asleep > 0) for (int i = today ? 0 : 1; i < 14; i++) l.add(i == 0 ? new WaveModel.Night(D, asleep, wake, 30) : new WaveModel.Night(D - i, 430, 510 + (i % 5 - 2) * 15, 30));
        return WaveModel.of(l, NOW, OFF, new ArrayList<>());
    }

    View render(Context c, WaveModel.Wave s, int w, int h, float lie, String name) throws Exception {
        RemoteViews all = WaveWidgetProvider.views(c, s, NOW, List.of(new float[] {w, h * lie}));
        java.lang.reflect.Method pick = RemoteViews.class.getMethod("getRemoteViewsToApply", Context.class, SizeF.class);
        RemoteViews rv = (RemoteViews) pick.invoke(all, c, new SizeF(w, h * lie));
        assertEquals(WaveWidgetProvider.LAYOUT[WaveWidgetProvider.pick(new float[] {w, h * lie})], rv.getLayoutId());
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
        if (sp < 11) bad(name, id + " kucuk yazi " + sp);
    }

    void bad(String name, String what) { problems++; System.out.println("SORUN " + name + ": " + what); }

    static Context context(float font, boolean night) {
        Configuration k = new Configuration(RuntimeEnvironment.getApplication().getResources().getConfiguration());
        k.fontScale = font;
        k.uiMode = (k.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | (night ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
        k.setLocale(Locale.forLanguageTag("tr-TR"));
        return new ContextThemeWrapper(RuntimeEnvironment.getApplication().createConfigurationContext(k), android.R.style.Theme_DeviceDefault);
    }

    void sheet(String file, WaveModel.Wave s, float font, boolean night, float lie) throws Exception {
        String p1 = "android.permission.health.READ_SLEEP";
        if (s.ready || file.contains("veriyok")) Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(p1);
        else Shadows.shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(p1);
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Istanbul"));
        Context c = context(font, night);
        int W = 1500 * 2, x = 24, y = 24, row = 0;
        Bitmap b = Bitmap.createBitmap(W, 2400 * 2, Bitmap.Config.ARGB_8888);
        Canvas g = new Canvas(b);
        g.drawColor(0xFF3A4652);
        Paint p = new Paint(1); p.setColor(-1); p.setTextSize(22);
        for (int[] cell : CELLS) {
            View v = render(c, s, cell[0], cell[1], lie, file + " " + cell[0] + "x" + cell[1]);
            if (x + v.getWidth() + 24 > W) { x = 24; y += row + 60; row = 0; }
            g.drawText(cell[0] + "x" + cell[1], x, y + 18, p);
            g.save(); g.translate(x, y + 28); g.clipRect(0, 0, v.getWidth(), v.getHeight()); v.draw(g); g.restore();
            x += v.getWidth() + 32; row = Math.max(row, v.getHeight());
        }
        Bitmap cut = Bitmap.createBitmap(b, 0, 0, W, Math.min(b.getHeight(), y + row + 60));
        File f = new File(System.getProperty("shots"), file + ".png");
        f.getParentFile().mkdirs();
        try (OutputStream o = new FileOutputStream(f)) { cut.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    @Test public void sheets() throws Exception {
        sheet("1-dususte", state(13.4, 510, 430, true), 1f, false, 1.1f);
        sheet("2-zirve-gece-buyukyazi", state(11.5, 510, 430, true), 1.3f, true, 1f);
        sheet("3-mahmur-azuyku", state(8.9, 510, 240, true), 1f, false, 1f);
        sheet("4-toparla-tahmini", state(17.2, 0, 1, false), 1.15f, false, 1f);
        sheet("5-geckalkti", state(15.2, 800, 500, true), 1f, true, 1f);
        sheet("6-yatmavakti", state(23.9, 480, 430, true), 1f, false, 1f);
        sheet("7-gecoldu", state(3, 480, 430, false), 1f, true, 1f);
        sheet("8-veriyok", state(12, 0, 0, true), 1f, false, 1f);
        sheet("9-izin", state(12, 0, 0, true), 1f, false, 1f);
        sheet("10-sabah-gelmedi", state(6.5, 510, 430, false), 1f, false, 1.1f);
        sheet("11-sabah-tahmini", state(8, 510, 430, false), 1f, false, 1.1f);
        System.out.println("SORUN SAYISI " + problems);
    }
}
