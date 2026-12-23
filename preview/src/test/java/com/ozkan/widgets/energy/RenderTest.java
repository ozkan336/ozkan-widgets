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
        {250, 100}, {374, 130}, {250, 160}, {340, 185}, {374, 204}, {130, 280}, {179, 419}, {250, 280}, {374, 419}, {412, 560}};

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
}
