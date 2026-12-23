package com.ozkan.widgets.energy;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.widget.RemoteViews;

import com.ozkan.widgets.R;

import java.util.List;

/**
 * Günde 4 kez "Enerjin kaç?" bildirimi; puan bildirimin üstünden verilir.
 * Saatler uyanışa göre. Tahmin bildirimde yazmaz: sayıyı görmek verilen puanı kendine çeker.
 */
final class EnergyAsk {
    private EnergyAsk() {}

    private static final int ID = 7310;
    private static final String CHANNEL = "energy_ask";
    /** Uyanıştan kaç saat sonra. Her pencere bir saat açık kalır. */
    static final double[] SLOTS = {2, 5.5, 9, 12.5};
    private static final int[] RATE = {R.id.energy_rate_1, R.id.energy_rate_2, R.id.energy_rate_3, R.id.energy_rate_4, R.id.energy_rate_5};

    static boolean on(Context c) {
        return EnergyStore.prefs(c).getBoolean("ask", true);
    }

    static void turn(Context c, boolean on) {
        EnergyStore.prefs(c).edit().putBoolean("ask", on).apply();
        if (!on) cancel(c);
    }

    static boolean allowed(Context c) {
        NotificationManager m = c.getSystemService(NotificationManager.class);
        return m != null && m.areNotificationsEnabled()
            && (Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED);
    }

    /** Sorma zamanı mı: pencere açık, gece değil, son 1,5 saatte puan ve son 2 saatte soru yok. */
    static boolean due(long now, long wake, int hour, long lastRating, long lastAsk) {
        if (hour < 8 || now - lastRating < 90 * EnergyModel.MIN || now - lastAsk < 2 * EnergyModel.HOUR) return false;
        double awake = (now - wake) / (double) EnergyModel.HOUR;
        for (double s : SLOTS) if (awake >= s && awake < s + 1) return true;
        return false;
    }

    /** Arka plan işi her turda çağırır. */
    static void check(Context c) {
        if (!on(c) || !allowed(c)) return;
        EnergyModel.Forecast f = EnergyStore.forecast(c);
        if (!f.ready) return;
        long now = System.currentTimeMillis();
        List<EnergyModel.Rating> all = EnergyStore.ratings(c);
        long last = all.isEmpty() ? 0 : all.get(all.size() - 1).at;
        if (!due(now, f.wake, EnergyWidgetProvider.local(now).getHour(), last, EnergyStore.prefs(c).getLong("asked_at", 0))) return;
        EnergyStore.prefs(c).edit().putLong("asked_at", now).apply();
        show(c);
    }

    static void show(Context c) {
        NotificationManager m = c.getSystemService(NotificationManager.class);
        if (m == null || Build.VERSION.SDK_INT < 26) return;
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Enerji sorusu", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("Günde en çok 4 kez enerjini sorar");
        m.createNotificationChannel(channel);
        m.notify(ID, new Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_energy)
            .setColor(c.getColor(R.color.sleep_ground))
            .setContentTitle("Enerjin kaç?")
            .setContentText("1 bitik, 5 zımba gibi")
            .setStyle(new Notification.DecoratedCustomViewStyle())
            .setCustomContentView(view(c, R.layout.energy_ask_small))
            .setCustomBigContentView(view(c, R.layout.energy_ask_big))
            .setContentIntent(EnergyWidgetProvider.open(c))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setTimeoutAfter(90 * EnergyModel.MIN)
            .build());
    }

    private static RemoteViews view(Context c, int layout) {
        RemoteViews v = new RemoteViews(c.getPackageName(), layout);
        for (int i = 0; i < RATE.length; i++) v.setOnClickPendingIntent(RATE[i], EnergyWidgetProvider.rateIntent(c, 750 + i, i + 1));
        return v;
    }

    static void cancel(Context c) {
        NotificationManager m = c.getSystemService(NotificationManager.class);
        if (m != null) m.cancel(ID);
    }
}
