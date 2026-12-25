package com.ozkan.widgets.battery;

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
    static final int[][] CELLS = {{130, 60}, {179, 90}, {250, 60}, {374, 90}, {130, 110}, {179, 125}, {130, 160}, {179, 204}, {200, 180},
        {250, 100}, {374, 130}, {250, 170}, {340, 185}, {346, 181}, {374, 204}, {130, 310}, {179, 419}, {250, 340}, {374, 419}, {412, 560}};
    static long NOW;
 static final long D = LocalDate.of(2026, 12, 25).toEpochDay(); static final int OFF=3*3600000;
 static BatteryModel.Inputs in(double hour,int seed,int sleepLast,double pulse,boolean dayHrv,boolean today){
  BatteryModel.Inputs in=new BatteryModel.Inputs(); in.offset=OFF; long mid=D*BatteryModel.DAY-OFF; in.now=mid+(long)(hour*3600000);
  Random r=new Random(seed);
  for(int d=0;d<14;d++){ if(d==0&&!today)continue; int a=d==0?sleepLast:420+r.nextInt(80); long m=mid-d*BatteryModel.DAY; in.sleeps.add(new BatteryModel.Sleep(m+30*60000,m+(30+a+25)*60000L,a,(int)(a*(.38+r.nextDouble()*.08)))); in.hrv.get(0).put(D-d,Math.log(45+r.nextInt(15))); in.rhr.get(0).put(D-d,56.0+r.nextInt(5)); }
  for(long s=in.now/900000-14*96;s<=in.now/900000;s++){ long m=Math.floorMod(s*900000+OFF,BatteryModel.DAY)/60000; int st=0; double b;
   if(m<480)b=54+r.nextInt(5); else {b=(70+r.nextInt(12))*pulse; if(r.nextInt(6)==0){st=400;b=95;} long day=(s*900000+OFF)/BatteryModel.DAY; if(day%2==0&&m>=17*60&&m<18*60+30){b=125;st=200;}}
   in.slots.put(s,new BatteryModel.Slot((int)b,0,st)); if(dayHrv&&m>540&&s%4==0)in.dayHrv.put(s,Math.log(38+r.nextInt(14))); }
  return in; }

    static BatteryModel.Forecast state(String n) {
        BatteryModel.Inputs in = in(n.equals("sabah") ? 9 : n.equals("gece") ? 23.4 : n.equals("spor") ? 19.2 : 14.4, 1, n.equals("kisa") ? 240 : 450, 1, true, !n.equals("bekliyor"));
        NOW = in.now;
        if (n.equals("gergin")) for (long s = in.now / 900000 - 8; s <= in.now / 900000; s++) in.slots.put(s, new BatteryModel.Slot(98, 0, 0));
        if (n.equals("geride")) for (long s = in.now / 900000 - 16; s <= in.now / 900000; s++) in.slots.remove(s);
        if (n.equals("izin")) in.sleeps.clear();
        return BatteryModel.forecast(in);
    }

    int problems = 0;

    View render(Context c, BatteryModel.Forecast s, int w, int h, String name) throws Exception {
        Map<SizeF, RemoteViews> map = new HashMap<>();
        for (int i = 0; i < BatteryWidgetProvider.LAYOUT.length; i++) map.put(new SizeF(BatteryWidgetProvider.FROM[i][0], BatteryWidgetProvider.FROM[i][1]), BatteryWidgetProvider.build(c, i, s, NOW));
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
        if (sp < 11 && !id.startsWith("battery_hour")) bad(name, id + " kucuk yazi " + sp);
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
        if (!state.equals("izin")) Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(BatteryHealth.BODY);
        else Shadows.shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(BatteryHealth.BODY);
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
        sheet("1-ogle", "ogle", 1f, false);
        sheet("2-spor-gece-buyukyazi", "spor", 1.3f, true);
        sheet("3-sabah", "sabah", 1f, false);
        sheet("4-gergin", "gergin", 1.15f, false);
        sheet("5-bekliyor", "bekliyor", 1f, false);
        sheet("6-izin", "izin", 1f, false);
        sheet("7-geride-kisa", "geride", 1f, false);
        sheet("8-gece", "gece", 1f, false);
        System.out.println("SORUN SAYISI " + problems);
    }

    @Test public void fixes() {
        Context c = RuntimeEnvironment.getApplication();
        long t = 1_800_000_000_000L;
        BatteryStore.fix(c, -1, t); assertEquals(1, BatteryStore.fixes(c).size());
        assertEquals("Düzeltme geri alındı", BatteryStore.fix(c, 1, t + 60000)); assertEquals(0, BatteryStore.fixes(c).size());
        BatteryStore.fix(c, 1, t); BatteryStore.fix(c, 1, t + 1000); BatteryStore.fix(c, -1, t + BatteryStore.UNDO + 5000);
        assertEquals(3, BatteryStore.fixes(c).size());
        assertEquals(0, BatteryHealth.device("nl.appyhapps.healthsync")); assertEquals(1, BatteryHealth.device("com.fitbit.FitbitMobile")); assertEquals(-1, BatteryHealth.device("com.x"));
    }
}
