package com.ozkan.widgets.wave;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.health.connect.HealthConnectException;
import android.health.connect.HealthConnectManager;
import android.health.connect.ReadRecordsRequestUsingFilters;
import android.health.connect.ReadRecordsResponse;
import android.health.connect.TimeInstantRangeFilter;
import android.health.connect.datatypes.StepsRecord;
import android.os.Build;
import android.os.OutcomeReceiver;
import android.util.Log;

import com.ozkan.widgets.sleep.SleepBridge;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Uyku (SleepBridge) ve adımı okur. Adım tek uygulamadan alınır: Fitbit, o yoksa en çok adımı yazan. Telefonda kalır. */
final class WaveHealth {
    private WaveHealth() {}

    static final String STEPS = "android.permission.health.READ_STEPS";
    private static final long EVERY = WaveModel.HOUR;

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("wave_widget", Context.MODE_PRIVATE);
    }

    static boolean canReadSteps(Context c) {
        return Build.VERSION.SDK_INT >= 34 && c.checkSelfPermission(STEPS) == PackageManager.PERMISSION_GRANTED;
    }

    /** then ana iş parçacığında bir kez çağrılır. now: bir saat dolmadan da adımı oku. */
    static void sync(Context context, boolean now, Runnable then) {
        Context c = context.getApplicationContext();
        SleepBridge.sync(c, () -> {
            long read = prefs(c).getLong("read_at", 0), t = System.currentTimeMillis();
            if (!canReadSteps(c) || !now && t - read < EVERY && t >= read) then.run();
            else try {
                Api34.read(c, then);
            } catch (RuntimeException e) {
                fail(e);
                then.run();
            }
        });
    }

    /** Okunamadıysa eldeki adımlar kalır. */
    private static void fail(Exception e) {
        Log.w("WaveHealth", "adım okunamadı", e);
    }

    static WaveClock.Rhythm rhythm(Context c, long now, int offset) {
        return WaveClock.of(canReadSteps(c) ? WaveClock.parse(prefs(c).getString("steps", "")) : new TreeMap<>(), now, offset);
    }

    /** Kaydı 10 dakikalık dilimlere süresine göre böler. */
    static void spread(Map<Long, Double> into, long start, long end, long count) {
        long length = Math.max(1, end - start);
        for (long s = Math.floorDiv(start, WaveClock.SLOT); s * WaveClock.SLOT < start + length; s++) {
            long part = Math.min(start + length, (s + 1) * WaveClock.SLOT) - Math.max(start, s * WaveClock.SLOT);
            into.merge(s, count * (double) part / length, Double::sum);
        }
    }

    static String pick(Map<String, Map<Long, Double>> all) {
        String best = null;
        double most = 0;
        for (Map.Entry<String, Map<Long, Double>> e : all.entrySet()) {
            double sum = 0;
            Set<Long> days = new HashSet<>();
            for (Map.Entry<Long, Double> s : e.getValue().entrySet()) {
                sum += s.getValue();
                days.add(s.getKey() / WaveClock.PER_DAY);
            }
            if (e.getKey().contains("fitbit") && days.size() >= 5) return e.getKey();
            if (sum > most) {
                most = sum;
                best = e.getKey();
            }
        }
        return best;
    }

    /** Android 14 sınıflarına dokunan her şey burada: eski telefonda bu sınıf hiç yüklenmez. */
    private static final class Api34 {
        static void read(Context c, Runnable then) {
            HealthConnectManager health = c.getSystemService(HealthConnectManager.class);
            if (health == null) then.run();
            else page(c, health, Instant.now(), -1, new HashMap<>(), 12, then);
        }

        private static void page(Context c, HealthConnectManager health, Instant now, long token, Map<String, Map<Long, Double>> all, int left, Runnable then) {
            ReadRecordsRequestUsingFilters.Builder<StepsRecord> b = new ReadRecordsRequestUsingFilters.Builder<>(StepsRecord.class)
                .setTimeRangeFilter(new TimeInstantRangeFilter.Builder().setStartTime(now.minusMillis((WaveClock.DAYS + 1) * WaveModel.DAY)).setEndTime(now).build())
                .setPageSize(5000);
            if (token != -1) b.setPageToken(token);
            health.readRecords(b.build(), c.getMainExecutor(), new OutcomeReceiver<ReadRecordsResponse<StepsRecord>, HealthConnectException>() {
                @Override
                public void onResult(ReadRecordsResponse<StepsRecord> r) {
                    try {
                        for (StepsRecord s : r.getRecords()) {
                            String source = s.getMetadata().getDataOrigin().getPackageName();
                            spread(all.computeIfAbsent(source == null ? "" : source, k -> new HashMap<>()), s.getStartTime().toEpochMilli(), s.getEndTime().toEpochMilli(), s.getCount());
                        }
                        if (r.getNextPageToken() != -1 && left > 1) {
                            page(c, health, now, r.getNextPageToken(), all, left - 1, then);
                            return;
                        }
                        String source = pick(all);
                        SharedPreferences.Editor e = prefs(c).edit().putLong("read_at", now.toEpochMilli());
                        if (source != null) {
                            TreeMap<Long, Integer> steps = new TreeMap<>();
                            for (Map.Entry<Long, Double> s : all.get(source).entrySet()) if (s.getValue() >= 0.5) steps.put(s.getKey(), (int) Math.round(s.getValue()));
                            e.putString("steps", WaveClock.write(steps)).putString("source", source);
                        }
                        e.apply();
                    } catch (RuntimeException e) {
                        fail(e);
                    }
                    then.run();
                }

                @Override
                public void onError(HealthConnectException e) {
                    fail(e);
                    then.run();
                }
            });
        }
    }
}
