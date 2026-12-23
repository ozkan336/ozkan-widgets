package com.ozkan.widgets.sleep;

import android.content.Context;

import java.time.LocalDate;
import java.util.Map;

/** Enerji widget'ının uyku verisine açılan kapısı: aynı geceler, aynı borç. */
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

    public static int debt(Context c) {
        return SleepStore.summarize(SleepStore.OK, SleepStore.need(c), SleepStore.parse(SleepStore.raw(c)), LocalDate.now().toEpochDay()).debt;
    }

    /** Her satır: kalkılan gün, uyunan, kalkış, yatakta uyanık (dakika). */
    public static long[][] nights(Context c) {
        Map<Long, SleepStore.Night> all = SleepStore.parse(SleepStore.raw(c));
        long[][] out = new long[all.size()][];
        int i = 0;
        for (Map.Entry<Long, SleepStore.Night> e : all.entrySet()) {
            SleepStore.Night n = e.getValue();
            out[i++] = new long[] {e.getKey(), n.asleep, n.wake, n.awake};
        }
        return out;
    }
}
