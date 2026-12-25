package com.ozkan.widgets.why;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.SizeF;
import android.view.View;
import android.widget.RemoteViews;

import com.ozkan.widgets.R;

import java.util.HashMap;
import java.util.Map;

/** "Yorgun musun?" widget'ı: iki kart, sonunda olası sebep ve tek öneri. Düzenler: native/gen_why_layouts.py */
public class WhyWidgetProvider extends AppWidgetProvider {
    static final String ACTION_TAP = "com.ozkan.widgets.why.TAP";

    static final int LOW = 0, SMALL = 1, WIDE = 2, TALL = 3, LARGE = 4;
    static final int[] ASK = {R.layout.why_ask_low, R.layout.why_ask_small, R.layout.why_ask_wide, R.layout.why_ask_tall, R.layout.why_ask_large};
    static final int[] SAY = {R.layout.why_say_low, R.layout.why_say_small, R.layout.why_say_wide, R.layout.why_say_tall, R.layout.why_say_large};
    /** Düzenin seçildiği en küçük hücre, dp. */
    static final float[][] FROM = {{40, 40}, {120, 150}, {220, 150}, {120, 270}, {240, 250}};

    @Override
    public void onEnabled(Context c) {
        WhyStore.dropEnergy(c);
        WhySyncJob.ensure(c);
    }

    @Override
    public void onDisabled(Context c) {
        // Haber geç gelebilir: bu arada widget yeniden konduysa iş kalsın.
        if (AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, WhyWidgetProvider.class)).length == 0) WhySyncJob.cancel(c);
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        WhySyncJob.ensure(c);
        updateAll(c);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) {
        update(c, m, id, WhyFlow.view(c, System.currentTimeMillis()));
    }

    @Override
    public void onReceive(Context c, Intent intent) {
        super.onReceive(c, intent);
        if (ACTION_TAP.equals(intent.getAction())) tap(c, intent.getStringExtra("token"), intent.getIntExtra("what", -1), -1);
    }

    static void tap(Context c, String token, int what, double lux) {
        WhyFlow.tap(c, token, what, lux, System.currentTimeMillis());
        updateAll(c);
    }

    static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, WhyWidgetProvider.class));
        if (ids.length == 0) return;
        WhySyncJob.ensure(c);
        WhyFlow.View v = WhyFlow.view(c, System.currentTimeMillis());
        for (int id : ids) update(c, m, id, v);
    }

    private static void update(Context c, AppWidgetManager m, int id, WhyFlow.View s) {
        if (Build.VERSION.SDK_INT >= 31) {
            Map<SizeF, RemoteViews> map = new HashMap<>();
            for (int i = 0; i < FROM.length; i++) map.put(new SizeF(FROM[i][0], FROM[i][1]), build(c, i, s));
            m.updateAppWidget(id, new RemoteViews(map));
        } else {
            m.updateAppWidget(id, build(c, WIDE, s));
        }
    }

    static RemoteViews build(Context c, int size, WhyFlow.View s) {
        RemoteViews v = new RemoteViews(c.getPackageName(), s.cards ? ASK[size] : SAY[size]);
        v.setOnClickPendingIntent(android.R.id.background, open(c));
        if (s.cards) {
            v.setTextViewText(R.id.why_label, s.label);
            v.setTextViewText(R.id.why_question, s.question);
            v.setTextViewText(R.id.why_left, s.left);
            v.setTextViewText(R.id.why_right, s.right);
            // Tek kelime tek satırda kalsın, yoksa yazı büyürken ortasından bölünüyor.
            v.setInt(R.id.why_left, "setMaxLines", lines(s.left));
            v.setInt(R.id.why_right, "setMaxLines", lines(s.right));
            v.setTextViewText(R.id.why_none, s.none);
            v.setViewVisibility(R.id.why_foot, s.none.isEmpty() ? View.GONE : View.VISIBLE);
            v.setTextViewText(R.id.why_back, s.back ? "Geri" : "");
            // İlk "Yorgunum" görünmez bir ekrandan geçer: ışık sensörünü arka plandaki app okuyamaz.
            v.setOnClickPendingIntent(R.id.why_left, s.start ? lit(c, s.token) : tapIntent(c, s.token, WhyModel.LEFT));
            v.setOnClickPendingIntent(R.id.why_right, tapIntent(c, s.token, WhyModel.RIGHT));
            v.setOnClickPendingIntent(R.id.why_none, tapIntent(c, s.token, WhyModel.NONE));
            v.setOnClickPendingIntent(R.id.why_back, s.back ? tapIntent(c, s.token, WhyFlow.BACK) : open(c));
            return v;
        }
        WhyText.Say y = s.say;
        v.setTextViewText(R.id.why_label, y.label);
        v.setTextViewText(R.id.why_title, y.title);
        if (size != LOW) {
            v.setTextViewText(R.id.why_reason, y.why);
            v.setViewVisibility(R.id.why_reason, y.why.isEmpty() ? View.GONE : View.VISIBLE);
        }
        v.setTextViewText(R.id.why_act, y.act);
        if (size == TALL || size == LARGE) {
            v.setTextViewText(R.id.why_note, y.note);
            v.setViewVisibility(R.id.why_note, y.note.isEmpty() ? View.GONE : View.VISIBLE);
        }
        v.setOnClickPendingIntent(R.id.why_again, tapIntent(c, s.token, WhyFlow.AGAIN));
        v.setViewVisibility(R.id.why_claude, s.tired ? View.VISIBLE : View.GONE);
        v.setOnClickPendingIntent(R.id.why_claude, activity(c, WhyTap.CLAUDE, s.token));
        return v;
    }

    private static int lines(String text) {
        return Math.min(3, text.split(" ").length);
    }

    static PendingIntent open(Context c) {
        return PendingIntent.getActivity(c, 820, new Intent(c, WhyActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Adres her adımda başka: eski çizimin düğmesi yeni adımı cevaplayamaz. */
    private static PendingIntent tapIntent(Context c, String token, int what) {
        Intent i = new Intent(ACTION_TAP).setClass(c, WhyWidgetProvider.class).setData(Uri.parse("why:" + token + "/" + what)).putExtra("token", token).putExtra("what", what);
        return PendingIntent.getBroadcast(c, 821, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent lit(Context c, String token) {
        return activity(c, WhyTap.TIRED, token);
    }

    private static PendingIntent activity(Context c, String action, String token) {
        Intent i = new Intent(action).setClass(c, WhyTap.class).setData(Uri.parse("why:" + token)).putExtra("token", token)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION | Intent.FLAG_ACTIVITY_MULTIPLE_TASK | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
        return PendingIntent.getActivity(c, 822, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
