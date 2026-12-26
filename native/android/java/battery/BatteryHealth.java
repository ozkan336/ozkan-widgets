package com.ozkan.widgets.battery;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.health.connect.AggregateRecordsGroupedByDurationResponse;
import android.health.connect.AggregateRecordsRequest;
import android.health.connect.HealthConnectException;
import android.health.connect.HealthConnectManager;
import android.health.connect.ReadRecordsRequestUsingFilters;
import android.health.connect.ReadRecordsResponse;
import android.health.connect.TimeInstantRangeFilter;
import android.health.connect.datatypes.AggregationType;
import android.health.connect.datatypes.HeartRateRecord;
import android.health.connect.datatypes.HeartRateVariabilityRmssdRecord;
import android.health.connect.datatypes.Record;
import android.health.connect.datatypes.RestingHeartRateRecord;
import android.health.connect.datatypes.SleepSessionRecord;
import android.health.connect.datatypes.StepsRecord;
import android.os.Build;
import android.os.OutcomeReceiver;
import android.util.Log;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * Pilin verisini Health Connect'ten okur, telefonda saklar. Hiçbir yere göndermez.
 * Kaynaklar (Özkan'ın kararı): uyku sadece Fitbit; nabız, dinlenik nabız ve HRV Huawei (Gadgetbridge ya da Health Sync).
 * Fitbit'in nabzı ve HRV'si ayrı saklanır, sadece Huawei'nin boş olduğu yerde ve kendi ortalamasıyla kullanılır.
 */
final class BatteryHealth {
    private BatteryHealth() {}

    static final String SLEEP = "android.permission.health.READ_SLEEP";
    static final String HEART = "android.permission.health.READ_HEART_RATE";
    static final String RESTING = "android.permission.health.READ_RESTING_HEART_RATE";
    static final String VARIABILITY = "android.permission.health.READ_HEART_RATE_VARIABILITY";
    static final String STEPS = "android.permission.health.READ_STEPS";
    static final String BACKGROUND = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND";
    static final String[] BODY = {SLEEP, HEART, RESTING, VARIABILITY, STEPS};
    private static final String TAG = "BatteryHealth";
    private static final int DAYS = 30, SLOT_DAYS = 14;

    static boolean supported() {
        return Build.VERSION.SDK_INT >= 34;
    }

    static boolean has(Context c, String permission) {
        return supported() && c.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    static List<String> missing(Context c) {
        List<String> out = new ArrayList<>();
        for (String p : BODY) if (!has(c, p)) out.add(p);
        return out;
    }

    /** Kaynağın cihazı; tanınmayan -1. Huawei saati Health Connect'e Gadgetbridge (doğrudan Bluetooth) ya da Health Sync (bulut) ile gelir. */
    static int device(String source) {
        return source.contains("gadgetbridge") || source.contains("healthsync") || source.contains("huawei") ? BatteryModel.WATCH : source.contains("fitbit") ? BatteryModel.BAND : -1;
    }

    /** then ana iş parçacığında bir kez çağrılır. */
    static void sync(Context context, Runnable then) {
        Context c = context.getApplicationContext();
        Runnable finish = () -> {
            BatteryWidgetProvider.updateAll(c);
            then.run();
        };
        if (!has(c, SLEEP)) {
            finish.run();
            return;
        }
        try {
            Api34.read(c, finish);
        } catch (RuntimeException e) {
            note(c, "genel", e);
            finish.run();
        }
    }

    private static void note(Context c, String what, Exception e) {
        Log.w(TAG, what + " okunamadı", e);
        String code = e instanceof HealthConnectException ? "kod " + ((HealthConnectException) e).getErrorCode() : e.getClass().getSimpleName();
        BatteryStore.prefs(c).edit().putString("error", what + ": " + code).apply();
    }

    /** Android 14 sınıflarına dokunan her şey burada: eski telefonda bu sınıf hiç yüklenmez. */
    private static final class Api34 {
        private final Context c;
        private final HealthConnectManager health;
        private final Executor main;
        private final ZoneId zone = ZoneId.systemDefault();
        private final Instant now = Instant.now();
        private final long today = now.atZone(zone).toLocalDate().toEpochDay();
        private final int offset = zone.getRules().getOffset(now).getTotalSeconds() * 1000;

        private Api34(Context c, HealthConnectManager health) {
            this.c = c;
            this.health = health;
            this.main = c.getMainExecutor();
        }

        static void read(Context c, Runnable then) {
            HealthConnectManager health = c.getSystemService(HealthConnectManager.class);
            if (health == null) {
                then.run();
                return;
            }
            BatteryStore.prefs(c).edit().remove("error").putLong("read_at", System.currentTimeMillis()).apply();
            Api34 a = new Api34(c, health);
            a.sleep(() -> a.variability(() -> a.resting(() -> a.slots(then))));
        }

        private <T extends Record> void records(Class<T> type, String what, Instant from, long page, List<T> into, int pagesLeft, Consumer<List<T>> then) {
            ReadRecordsRequestUsingFilters.Builder<T> b = new ReadRecordsRequestUsingFilters.Builder<>(type)
                .setTimeRangeFilter(new TimeInstantRangeFilter.Builder().setStartTime(from).setEndTime(now.plusSeconds(60)).build())
                .setPageSize(5000);
            if (page != -1) b.setPageToken(page);
            try {
                health.readRecords(b.build(), main, new OutcomeReceiver<ReadRecordsResponse<T>, HealthConnectException>() {
                    @Override
                    public void onResult(ReadRecordsResponse<T> r) {
                        into.addAll(r.getRecords());
                        if (r.getNextPageToken() != -1 && pagesLeft > 1) records(type, what, from, r.getNextPageToken(), into, pagesLeft - 1, then);
                        else then.accept(into);
                    }

                    @Override
                    public void onError(HealthConnectException e) {
                        note(c, what, e);
                        then.accept(null);
                    }
                });
            } catch (RuntimeException e) {
                note(c, what, e);
                then.accept(null);
            }
        }

        private static String source(Record r) {
            String s = r.getMetadata().getDataOrigin().getPackageName();
            return s == null ? "" : s;
        }

        /** Sadece Fitbit'in uykusu. Çakışan iki kayıttan uzun olan kalır. */
        private void sleep(Runnable then) {
            records(SleepSessionRecord.class, "uyku", now.minus(Duration.ofDays(DAYS)), -1, new ArrayList<>(), 2, all -> {
                if (all != null) {
                    TreeMap<Long, double[]> out = new TreeMap<>();
                    for (SleepSessionRecord r : all) {
                        if (device(source(r)) != BatteryModel.BAND) continue;
                        long asleep = 0, deep = 0;
                        for (SleepSessionRecord.Stage s : r.getStages()) {
                            long len = Duration.between(s.getStartTime(), s.getEndTime()).getSeconds();
                            int type = s.getType();
                            boolean rich = type == SleepSessionRecord.StageType.STAGE_TYPE_SLEEPING_DEEP || type == SleepSessionRecord.StageType.STAGE_TYPE_SLEEPING_REM;
                            if (rich) deep += len;
                            if (rich || type == SleepSessionRecord.StageType.STAGE_TYPE_SLEEPING || type == SleepSessionRecord.StageType.STAGE_TYPE_SLEEPING_LIGHT) asleep += len;
                        }
                        // Evresi yazılmamış kayıt (kısa şekerleme): tamamı uyku sayılır.
                        if (asleep == 0) asleep = Duration.between(r.getStartTime(), r.getEndTime()).getSeconds();
                        long start = r.getStartTime().toEpochMilli() / BatteryModel.MIN, end = r.getEndTime().toEpochMilli() / BatteryModel.MIN;
                        boolean lose = false;
                        for (Map.Entry<Long, double[]> e : out.entrySet()) lose |= e.getKey() < end && start < e.getValue()[0] && e.getValue()[1] >= asleep / 60;
                        if (lose || end <= start) continue;
                        out.entrySet().removeIf(e -> e.getKey() < end && start < e.getValue()[0]);
                        out.put(start, new double[] {end, asleep / 60, deep / 60});
                    }
                    if (!out.isEmpty() || BatteryStore.prefs(c).getString("sleeps", "").isEmpty()) BatteryStore.put(c, "sleeps", out);
                }
                then.run();
            });
        }

        private static void add(Map<Long, List<Double>> to, long key, double value) {
            to.computeIfAbsent(key, k -> new ArrayList<>()).add(value);
        }

        /** Ortalamaları eskilerin üstüne yazar. Okunmayan eski günler durur. */
        private void merge(String key, Map<Long, List<Double>> fresh, long oldest) {
            TreeMap<Long, double[]> all = BatteryStore.series(c, key, 1);
            for (Map.Entry<Long, List<Double>> e : fresh.entrySet()) {
                double sum = 0;
                for (double v : e.getValue()) sum += v;
                all.put(e.getKey(), new double[] {sum / e.getValue().size()});
            }
            BatteryStore.put(c, key, new TreeMap<>(all.tailMap(oldest)));
        }

        private boolean asleep(TreeMap<Long, double[]> sleeps, long minute) {
            Map.Entry<Long, double[]> e = sleeps.floorEntry(minute);
            return e != null && minute < e.getValue()[0];
        }

        /** Uykuda ölçülen geceye, uyanıkken ölçülen (sadece Huawei) gündüz dilimine yazılır. */
        private void variability(Runnable then) {
            if (!has(c, VARIABILITY)) {
                then.run();
                return;
            }
            records(HeartRateVariabilityRmssdRecord.class, "HRV", now.minus(Duration.ofDays(DAYS)), -1, new ArrayList<>(), 6, all -> {
                if (all != null) {
                    TreeMap<Long, double[]> sleeps = BatteryStore.series(c, "sleeps", 3);
                    List<Map<Long, List<Double>>> nights = List.of(new TreeMap<>(), new TreeMap<>());
                    Map<Long, List<Double>> day = new TreeMap<>();
                    for (HeartRateVariabilityRmssdRecord r : all) {
                        int dev = device(source(r));
                        double v = r.getHeartRateVariabilityMillis();
                        if (dev < 0 || v <= 0) continue;
                        long at = r.getTime().toEpochMilli();
                        int hour = r.getTime().atZone(zone).getHour();
                        boolean sleeping = asleep(sleeps, at / BatteryModel.MIN);
                        // Bileklik takılmamış gece: 00-07 arası uyku sayılır.
                        if (sleeping || hour < 7) add(nights.get(dev), BatteryModel.wakeDay(at, offset), Math.log(v));
                        else if (dev == BatteryModel.WATCH && hour >= 9) add(day, Math.floorDiv(at, BatteryModel.SLOT), Math.log(v));
                    }
                    for (int dev = 0; dev < 2; dev++) merge("hrv" + dev, nights.get(dev), today - 45);
                    merge("day_hrv", day, (today - DAYS) * BatteryModel.DAY / BatteryModel.SLOT);
                }
                then.run();
            });
        }

        private void resting(Runnable then) {
            if (!has(c, RESTING)) {
                then.run();
                return;
            }
            records(RestingHeartRateRecord.class, "dinlenik nabız", now.minus(Duration.ofDays(DAYS)), -1, new ArrayList<>(), 2, all -> {
                if (all != null) {
                    List<Map<Long, List<Double>>> days = List.of(new TreeMap<>(), new TreeMap<>());
                    for (RestingHeartRateRecord r : all) {
                        int dev = device(source(r));
                        if (dev >= 0 && r.getBeatsPerMinute() > 0) add(days.get(dev), r.getTime().atZone(zone).toLocalDate().toEpochDay(), r.getBeatsPerMinute());
                    }
                    for (int dev = 0; dev < 2; dev++) merge("rhr" + dev, days.get(dev), today - 45);
                }
                then.run();
            });
        }

        /**
         * Nabız örnekleri kendi saatlerine göre dilimlere bölünür. Health Connect'in hazır ortalaması kullanılmaz:
         * bir saatlik kaydın tamamını başladığı dilime yazıyor (denendi). Sayfa sayfa toplanır, örnekler bellekte birikmez.
         */
        private void pulse(Instant from, long page, int pagesLeft, List<Map<Long, long[]>> into, Consumer<List<Map<Long, long[]>>> then) {
            ReadRecordsRequestUsingFilters.Builder<HeartRateRecord> b = new ReadRecordsRequestUsingFilters.Builder<>(HeartRateRecord.class)
                .setTimeRangeFilter(new TimeInstantRangeFilter.Builder().setStartTime(from).setEndTime(now.plusSeconds(60)).build())
                .setPageSize(2000);
            if (page != -1) b.setPageToken(page);
            try {
                health.readRecords(b.build(), main, new OutcomeReceiver<ReadRecordsResponse<HeartRateRecord>, HealthConnectException>() {
                    @Override
                    public void onResult(ReadRecordsResponse<HeartRateRecord> r) {
                        for (HeartRateRecord h : r.getRecords()) {
                            int dev = device(source(h));
                            if (dev < 0) continue;
                            for (HeartRateRecord.HeartRateSample x : h.getSamples()) {
                                long[] sum = into.get(dev).computeIfAbsent(Math.floorDiv(x.getTime().toEpochMilli(), BatteryModel.SLOT), k -> new long[2]);
                                sum[0] += x.getBeatsPerMinute();
                                sum[1]++;
                            }
                        }
                        if (r.getNextPageToken() != -1 && pagesLeft > 1) pulse(from, r.getNextPageToken(), pagesLeft - 1, into, then);
                        else then.accept(into);
                    }

                    @Override
                    public void onError(HealthConnectException e) {
                        note(c, "nabız", e);
                        then.accept(null);
                    }
                });
            } catch (RuntimeException e) {
                note(c, "nabız", e);
                then.accept(null);
            }
        }

        private void group(AggregationType<Long> type, String what, Instant from, Consumer<Map<Long, Long>> then) {
            AggregateRecordsRequest.Builder<Long> b = new AggregateRecordsRequest.Builder<Long>(new TimeInstantRangeFilter.Builder().setStartTime(from).setEndTime(now).build())
                .addAggregationType(type);
            try {
                health.aggregateGroupByDuration(b.build(), Duration.ofMillis(BatteryModel.SLOT), main, new OutcomeReceiver<List<AggregateRecordsGroupedByDurationResponse<Long>>, HealthConnectException>() {
                    @Override
                    public void onResult(List<AggregateRecordsGroupedByDurationResponse<Long>> rows) {
                        Map<Long, Long> out = new HashMap<>();
                        for (AggregateRecordsGroupedByDurationResponse<Long> r : rows) {
                            Long v = r.get(type);
                            if (v != null && v > 0) out.put(Math.floorDiv(r.getStartTime().toEpochMilli(), BatteryModel.SLOT), v);
                        }
                        then.accept(out);
                    }

                    @Override
                    public void onError(HealthConnectException e) {
                        note(c, what, e);
                        then.accept(null);
                    }
                });
            } catch (RuntimeException e) {
                note(c, what, e);
                then.accept(null);
            }
        }

        /** Toplamı Health Connect verir, aynı adımı iki uygulamadan saymaz. Kaynak öncelik listesinde değilse boş gelir: tek uygulamadan elle toplanır. */
        private void steps(Instant from, Consumer<Map<Long, Long>> then) {
            if (!has(c, STEPS)) {
                then.accept(new HashMap<>());
                return;
            }
            group(StepsRecord.STEPS_COUNT_TOTAL, "adım", from, total -> {
                if (total == null || !total.isEmpty()) {
                    then.accept(total);
                    return;
                }
                records(StepsRecord.class, "adım", from, -1, new ArrayList<>(), 6, all -> {
                    if (all == null) {
                        then.accept(null);
                        return;
                    }
                    Map<String, Map<Long, Long>> by = new HashMap<>();
                    Map<String, Long> sums = new HashMap<>();
                    for (StepsRecord r : all) {
                        long a = r.getStartTime().toEpochMilli(), b = Math.max(a + 1, r.getEndTime().toEpochMilli());
                        for (long s = Math.floorDiv(a, BatteryModel.SLOT); s * BatteryModel.SLOT < b; s++) {
                            double share = (Math.min(b, (s + 1) * BatteryModel.SLOT) - Math.max(a, s * BatteryModel.SLOT)) / (double) (b - a);
                            by.computeIfAbsent(source(r), k -> new HashMap<>()).merge(s, Math.round(r.getCount() * share), Long::sum);
                        }
                        sums.merge(source(r), r.getCount(), Long::sum);
                    }
                    String best = null;
                    for (Map.Entry<String, Long> e : sums.entrySet()) if (best == null || e.getValue() > sums.get(best)) best = e.getKey();
                    then.accept(best == null ? new HashMap<>() : by.get(best));
                });
            });
        }

        /** 15 dakikalık nabız ve adım. Huawei boşsa o dilime Fitbit'inki, cihazı işaretlenerek girer. Günde bir iki hafta, arada son iki gün okunur. */
        private void slots(Runnable then) {
            SharedPreferences p = BatteryStore.prefs(c);
            boolean full = p.getString("slots", "").isEmpty() || Math.abs(now.toEpochMilli() - p.getLong("full_at", 0)) > BatteryModel.DAY;
            long day = BatteryModel.DAY / BatteryModel.SLOT, last = Math.floorDiv(now.toEpochMilli(), BatteryModel.SLOT), oldest = last - SLOT_DAYS * day, first = full ? oldest : last - 2 * day;
            Instant from = Instant.ofEpochMilli(first * BatteryModel.SLOT);
            Consumer<List<Map<Long, long[]>>> withPulse = beats -> steps(from, steps -> {
                TreeMap<Long, double[]> old = BatteryStore.series(c, "slots", 3), out = new TreeMap<>(old.subMap(oldest, Math.max(oldest, first)));
                for (long s = first; s <= last; s++) {
                    double[] was = old.getOrDefault(s, new double[3]), now = {0, 0, 0};
                    // null: okunamadı, eldeki kalır. Boş: o dilimde veri yok.
                    if (beats == null) {
                        now[0] = was[0];
                        now[1] = was[1];
                    } else {
                        for (int dev = 0; dev < 2 && now[0] == 0; dev++) {
                            long[] sum = beats.get(dev).get(s);
                            if (sum == null) continue;
                            now[0] = Math.round(sum[0] / (double) sum[1]);
                            now[1] = dev;
                        }
                    }
                    now[2] = steps == null ? was[2] : steps.getOrDefault(s, 0L);
                    if (now[0] > 0 || now[2] > 0) out.put(s, now);
                }
                BatteryStore.put(c, "slots", out);
                if (full && beats != null && steps != null) p.edit().putLong("full_at", this.now.toEpochMilli()).apply();
                then.run();
            });
            if (has(c, HEART)) pulse(from, -1, 60, List.of(new HashMap<>(), new HashMap<>()), withPulse);
            else withPulse.accept(List.of(new HashMap<>(), new HashMap<>()));
        }
    }
}
