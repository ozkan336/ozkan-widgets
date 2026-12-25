package com.ozkan.widgets.why;

import android.app.Activity;
import android.appwidget.*;
import android.content.ComponentName;
import android.os.Bundle;
import android.util.*;
import android.widget.*;

/** Test: widget'ı gerçek AppWidgetHost'a 4x2, 2x2 ve 4x3 koyar. */
public class Host extends Activity {
    AppWidgetHost host;
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        AppWidgetManager m = AppWidgetManager.getInstance(this);
        host = new AppWidgetHost(this, 77);
        host.deleteHost();
        LinearLayout page = new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL); page.setPadding(40, 160, 40, 40); page.setBackgroundColor(0xFF3A4652);
        setContentView(page);
        float d = getResources().getDisplayMetrics().density;
        for (int[] cell : new int[][] {{360, 180}, {170, 185}, {360, 290}}) {
            int id = host.allocateAppWidgetId();
            ComponentName p = new ComponentName(this, WhyWidgetProvider.class);
            boolean ok = m.bindAppWidgetIdIfAllowed(id, p);
            Log.i("HOSTTEST", "bagla " + ok);
            if (!ok) return;
            AppWidgetProviderInfo info = m.getAppWidgetInfo(id);
            AppWidgetHostView v = host.createView(this, id, info);
            v.setPadding(0, 0, 0, 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (cell[0] * d), (int) (cell[1] * d)); lp.bottomMargin = 40;
            page.addView(v, lp);
            v.updateAppWidgetSize(new Bundle(), java.util.List.of(new SizeF(cell[0], cell[1])));
        }
    }
    @Override protected void onStart() { super.onStart(); host.startListening(); }
    @Override protected void onStop() { super.onStop(); host.stopListening(); }
}
