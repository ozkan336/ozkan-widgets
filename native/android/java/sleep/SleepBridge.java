package com.ozkan.widgets.sleep;

import android.content.Context;

import java.util.Map;

/** "Yorgun musun?" widget'ının uyku verisine açılan kapısı. */
public final class SleepBridge {
    private SleepBridge() {}

    public static boolean canRead(Context c) {
        return SleepHealth.canRead(c);
    }

    public static boolean canReadInBackground(Context c) {
        return SleepHealth.canReadInBackground(c);
    }

    /** Uykuyu okur; sonuç ne olursa olsun then ana iş parçacığında bir kez çağrılır. */
    public static void sync(Context c, Runnable then) {
        SleepHealth.sync(c, (ok, changed) -> then.run());
    }

    /** Son okuma ne zaman denendi, ms; hiç denenmediyse 0. */
    public static long readAt(Context c) {
        return SleepStore.readAt(c);
    }

    /** Son okumanın hatası, yoksa boş. */
    public static String readError(Context c) {
        return SleepStore.readError(c);
    }

    /** Uykuyu yazan Fitbit uygulaması (Google Health). */
    public static String fitbitApp(Context c) {
        return SleepStore.fitbitApp(c);
    }

    /** Fitbit'in Health Connect'e yazdığı en yeni uykunun bitişi, ms; yoksa 0. */
    public static long fitbitLast(Context c) {
        return SleepStore.fitbitLast(c);
    }

    public static int need(Context c) {
        return SleepStore.need(c);
    }

    /** Sadece Fitbit'in ölçtüğü geceler. Her satır: kalkılan gün, uyunan, kalkış, yatakta uyanık (dakika). */
    public static long[][] fitbitNights(Context c) {
        Map<Long, SleepStore.Night> all = SleepStore.parse(SleepStore.raw(c));
        all.keySet().removeIf(day -> !SleepStore.fromFitbit(c, day));
        long[][] out = new long[all.size()][];
        int i = 0;
        for (Map.Entry<Long, SleepStore.Night> e : all.entrySet()) {
            SleepStore.Night n = e.getValue();
            out[i++] = new long[] {e.getKey(), n.asleep, n.wake, n.awake};
        }
        return out;
    }
}
