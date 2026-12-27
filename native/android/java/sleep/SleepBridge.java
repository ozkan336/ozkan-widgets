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
