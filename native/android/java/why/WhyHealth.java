package com.ozkan.widgets.why;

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
import android.health.connect.datatypes.DataOrigin;
import android.health.connect.datatypes.HeartRateRecord;
import android.health.connect.datatypes.HeartRateVariabilityRmssdRecord;
import android.health.connect.datatypes.Record;
import android.health.connect.datatypes.RestingHeartRateRecord;
import android.health.connect.datatypes.StepsRecord;
import android.os.Build;
import android.os.OutcomeReceiver;
import android.util.Log;

import com.ozkan.widgets.sleep.SleepBridge;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * Nabız, dinlenik nabız, HRV ve adımı Health Connect'ten okur, telefonda saklar. Hiçbir yere göndermez.
 * Kaynak kararı Özkan'ın (25 Aralık 2026): uyku sadece Fitbit'ten; HRV, dinlenik nabız ve nabız Huawei'den (Gadgetbridge ya da Health Sync).
 * Huawei'nin olmadığı gün Fitbit'inki kullanılır ama sadece Fitbit'in kendi ortalamasıyla kıyaslanır. Stres hiçbir yerden okunmaz.
 */
final class WhyHealth {
    private WhyHealth() {}

    static final String HEART = "android.permission.health.READ_HEART_RATE";
    static final String RESTING = "android.permission.health.READ_RESTING_HEART_RATE";
    static final String VARIABILITY = "android.permission.health.READ_HEART_RATE_VARIABILITY";
    static final String STEPS = "android.permission.health.READ_STEPS";
    static final String SLEEP = "android.permission.health.READ_SLEEP";
    static final String BACKGROUND = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND";
    static final String[] BODY = {SLEEP, HEART, RESTING, VARIABILITY, STEPS};
    private static final String TAG = "WhyHealth";
    private static final int PAST_DAYS = 14;
    private static final long PROBE_EVERY = 6 * WhyModel.HOUR;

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

    /** Önce uyku, sonra beden, sonra hava. then ana iş parçacığında bir kez çağrılır. probe: nabız sıklığını şimdi ölç. */
    static void sync(Context context, boolean probe, Runnable then) {
        Context c = context.getApplicationContext();
        Runnable finish = () -> {
            WhyWidgetProvider.updateAll(c);
            then.run();
        };
        Runnable weather = () -> WhyWeather.refresh(c, finish);
        Runnable body = () -> {
            if (!supported()) {
                weather.run();
                return;
            }
            try {
                Api34.read(c, probe, weather);
            } catch (RuntimeException e) {
                note(c, "genel", e);
                weather.run();
            }
        };
        if (SleepBridge.canRead(c)) SleepBridge.sync(c, body);
        else body.run();
    }

    private static void note(Context c, String what, Exception e) {
        Log.w(TAG, what + " okunamadı", e);
        String code = e instanceof HealthConnectException ? "kod " + ((HealthConnectException) e).getErrorCode() : e.getClass().getSimpleName();
        WhyStore.prefs(c).edit().putString("error", what + ": " + code).apply();
    }

    /** Nabız: Huawei yazmışsa o, yoksa en çok kaydı olan uygulama. */
    static String pick(Map<String, Integer> counts) {
        String best = null;
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            if (best == null) best = e.getKey();
            else if (huawei(e.getKey()) != huawei(best) ? huawei(e.getKey()) : e.getValue() > counts.get(best)) best = e.getKey();
        }
        return best;
    }

    /** Huawei verisi Health Connect'e Gadgetbridge (doğrudan Bluetooth) ya da Health Sync (bulut) ile gelir. */
    static boolean huawei(String source) {
        return source.contains("gadgetbridge") || source.contains("healthsync") || source.contains("huawei");
    }

    static boolean fitbit(String source) {
        return source.contains("fitbit");
    }

    static String name(String source) {
        return fitbit(source) ? "Google Health" : huawei(source) ? source.contains("gadgetbridge") ? "Huawei (Gadgetbridge)" : "Huawei (Health Sync)" : source;
    }

    /** Nabız sıklığı testi: son 24 saatte kaç ölçüm, kaç saatte var, araları ne kadar. */
    static String describe(List<Long> times, long now) {
        if (times.isEmpty()) return "0|0|0|0";
        Collections.sort(times);
        boolean[] seen = new boolean[24];
        List<Long> gaps = new ArrayList<>();
        long longest = 0;
        for (int i = 0; i < times.size(); i++) {
            seen[(int) Math.max(0, Math.min(23, (now - times.get(i)) / WhyModel.HOUR))] = true;
            if (i == 0) continue;
            long gap = times.get(i) - times.get(i - 1);
            gaps.add(gap);
            longest = Math.max(longest, gap);
        }
        Collections.sort(gaps);
        int hours = 0;
        for (boolean b : seen) if (b) hours++;
        return times.size() + "|" + hours + "|" + (gaps.isEmpty() ? 0 : gaps.get(gaps.size() / 2) / 1000) + "|" + longest / 1000;
    }

    /** Android 14 sınıflarına dokunan her şey burada: eski telefonda bu sınıf hiç yüklenmez. */
    private static final class Api34 {
        private final Context c;
        private final HealthConnectManager health;
        private final Executor main;
        private final ZoneId zone = ZoneId.systemDefault();
        private final Instant now = Instant.now();

        private Api34(Context c, HealthConnectManager health) {
            this.c = c;
            this.health = health;
            this.main = c.getMainExecutor();
        }

        static void read(Context c, boolean probe, Runnable then) {
            HealthConnectManager health = c.getSystemService(HealthConnectManager.class);
            if (health == null) {
                then.run();
                return;
            }
            WhyStore.prefs(c).edit().remove("error").putLong("read_at", System.currentTimeMillis()).apply();
            Api34 a = new Api34(c, health);
            // Önce saatler: gündüz HRV'si hareketsiz saati onlardan bilir.
            a.probe(probe, () -> a.hours(() -> a.variability(() -> a.resting(then))));
        }

        private <T extends Record> void records(Class<T> type, String what, Instant from, long page, List<T> into, int pagesLeft, Consumer<List<T>> then) {
            ReadRecordsRequestUsingFilters.Builder<T> b = new ReadRecordsRequestUsingFilters.Builder<>(type)
                .setTimeRangeFilter(new TimeInstantRangeFilter.Builder().setStartTime(from).setEndTime(now).build())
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

        private static <T extends Record> List<T> oneSource(List<T> all) {
            Map<String, Integer> counts = new HashMap<>();
            for (T r : all) counts.merge(source(r), 1, Integer::sum);
            String best = pick(counts);
            List<T> out = new ArrayList<>();
            for (T r : all) if (source(r).equals(best)) out.add(r);
            return out;
        }

        /** Uyku içi ölçüm kalkılan güne yazılır. */
        private long day(Instant at) {
            ZonedDateTime t = at.atZone(zone);
            return t.toLocalDate().toEpochDay() + (t.getHour() >= 20 ? 1 : 0);
        }

        private static double mean(List<Double> v) {
            double sum = 0;
            for (double x : v) sum += x;
            return sum / v.size();
        }

        /** Eldeki eski kayıtlar durur: Health Connect'in geriye dönük sınırı ortalamayı kısaltmasın. */
        private void merge(String key, Map<Long, List<Double>> fresh, long from) {
            TreeMap<Long, double[]> all = WhyStore.parse(WhyStore.prefs(c).getString(key, ""), 1);
            for (Map.Entry<Long, List<Double>> e : fresh.entrySet()) all.put(e.getKey(), new double[] {mean(e.getValue())});
            WhyStore.put(c, key, new TreeMap<>(all.tailMap(from)));
        }

        /** Seri adı kaynağa göre ayrılır: iki cihazın ölçümü asla aynı ortalamaya girmez. Üçüncü bir kaynak sayılmaz. */
        private static String tail(String source) {
            return huawei(source) ? "_h" : fitbit(source) ? "_f" : null;
        }

        private void variability(Runnable then) {
            if (!has(c, VARIABILITY)) {
                then.run();
                return;
            }
            records(HeartRateVariabilityRmssdRecord.class, "HRV", now.minus(Duration.ofDays(30)), -1, new ArrayList<>(), 4, all -> {
                if (all != null) {
                    Map<String, Map<Long, List<Double>>> nights = new HashMap<>();
                    Map<Long, List<Double>> days = new TreeMap<>();
                    TreeMap<Long, double[]> hours = WhyStore.parse(WhyStore.prefs(c).getString("hours", ""), 2);
                    for (HeartRateVariabilityRmssdRecord r : all) {
                        double v = r.getHeartRateVariabilityMillis();
                        String tail = tail(source(r));
                        if (v <= 0 || tail == null) continue;
                        int hour = r.getTime().atZone(zone).getHour();
                        long slot = Math.floorDiv(r.getTime().toEpochMilli(), WhyModel.HOUR);
                        if (hour < 9 || hour >= 23) nights.computeIfAbsent("hrv" + tail, k -> new TreeMap<>()).computeIfAbsent(day(r.getTime()), k -> new ArrayList<>()).add(Math.log(v));
                        else if (tail.equals("_h")) {
                            // Gündüz HRV'si yalnızca Huawei'den ve hareketsiz saatten; yürürken ölçülen gürültüdür.
                            double[] h = hours.get(slot);
                            if (h != null && h[1] < 500) days.computeIfAbsent(slot, k -> new ArrayList<>()).add(Math.log(v));
                        }
                    }
                    long today = now.atZone(zone).toLocalDate().toEpochDay();
                    for (Map.Entry<String, Map<Long, List<Double>>> e : nights.entrySet()) merge(e.getKey(), e.getValue(), today - 45);
                    merge("day_hrv", days, Math.floorDiv(now.toEpochMilli(), WhyModel.HOUR) - 30 * 24);
                }
                then.run();
            });
        }

        private void resting(Runnable then) {
            if (!has(c, RESTING)) {
                then.run();
                return;
            }
            records(RestingHeartRateRecord.class, "dinlenik nabız", now.minus(Duration.ofDays(30)), -1, new ArrayList<>(), 2, all -> {
                if (all != null) {
                    Map<String, Map<Long, List<Double>>> days = new HashMap<>();
                    for (RestingHeartRateRecord r : all) {
                        String tail = tail(source(r));
                        if (tail != null) days.computeIfAbsent("rhr" + tail, k -> new TreeMap<>()).computeIfAbsent(r.getTime().atZone(zone).toLocalDate().toEpochDay(), k -> new ArrayList<>()).add((double) r.getBeatsPerMinute());
                    }
                    for (Map.Entry<String, Map<Long, List<Double>>> e : days.entrySet()) merge(e.getKey(), e.getValue(), now.atZone(zone).toLocalDate().toEpochDay() - 45);
                }
                then.run();
            });
        }

        private void probe(boolean force, Runnable then) {
            SharedPreferences p = WhyStore.prefs(c);
            if (!has(c, HEART) || !force && now.toEpochMilli() - p.getLong("probe_at", 0) < PROBE_EVERY) {
                then.run();
                return;
            }
            records(HeartRateRecord.class, "nabız", now.minus(Duration.ofHours(24)), -1, new ArrayList<>(), 8, all -> {
                if (all != null) {
                    Map<String, List<Long>> times = new TreeMap<>();
                    for (HeartRateRecord r : all) {
                        List<Long> list = times.computeIfAbsent(source(r), k -> new ArrayList<>());
                        for (HeartRateRecord.HeartRateSample s : r.getSamples()) {
                            if (!s.getTime().isBefore(now.minus(Duration.ofHours(24)))) list.add(s.getTime().toEpochMilli());
                        }
                    }
                    Map<String, Integer> counts = new HashMap<>();
                    StringBuilder b = new StringBuilder();
                    for (Map.Entry<String, List<Long>> e : times.entrySet()) {
                        counts.put(e.getKey(), e.getValue().size());
                        b.append(e.getKey()).append('|').append(describe(e.getValue(), now.toEpochMilli())).append('\n');
                    }
                    SharedPreferences.Editor e = p.edit().putString("probe", b.toString()).putLong("probe_at", now.toEpochMilli());
                    String best = pick(counts);
                    // Saatler her okumada iki haftalık yeniden çekilir: kaynak değişse de seri tek kaynaktan kalır.
                    if (best != null) e.putString("source", best);
                    e.apply();
                }
                then.run();
            });
        }

        private void group(AggregationType<Long> type, String what, String source, Instant from, Consumer<Map<Long, Long>> then) {
            AggregateRecordsRequest.Builder<Long> b = new AggregateRecordsRequest.Builder<Long>(new TimeInstantRangeFilter.Builder().setStartTime(from).setEndTime(now).build())
                .addAggregationType(type);
            if (source != null && !source.isEmpty()) b.addDataOriginsFilter(new DataOrigin.Builder().setPackageName(source).build());
            try {
                health.aggregateGroupByDuration(b.build(), Duration.ofHours(1), main, new OutcomeReceiver<List<AggregateRecordsGroupedByDurationResponse<Long>>, HealthConnectException>() {
                    @Override
                    public void onResult(List<AggregateRecordsGroupedByDurationResponse<Long>> rows) {
                        Map<Long, Long> out = new HashMap<>();
                        for (AggregateRecordsGroupedByDurationResponse<Long> r : rows) {
                            Long v = r.get(type);
                            if (v != null && v > 0) out.put(Math.floorDiv(r.getStartTime().toEpochMilli(), WhyModel.HOUR), v);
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

        private void walked(Instant from, Consumer<Map<Long, Long>> then) {
            records(StepsRecord.class, "adım", from, -1, new ArrayList<>(), 6, all -> {
                if (all == null) {
                    then.accept(null);
                    return;
                }
                Map<Long, Long> out = new HashMap<>();
                for (StepsRecord r : oneSource(all)) out.merge(Math.floorDiv(r.getStartTime().toEpochMilli(), WhyModel.HOUR), r.getCount(), Long::sum);
                then.accept(out);
            });
        }

        /** Son iki haftanın saat saat ortalama nabzı ve adımı. */
        private void hours(Runnable then) {
            Instant from = Instant.ofEpochMilli((Math.floorDiv(now.toEpochMilli(), WhyModel.HOUR) - PAST_DAYS * 24L) * WhyModel.HOUR);
            Consumer<Map<Long, Long>> withPulse = pulse -> {
                Consumer<Map<Long, Long>> withSteps = steps -> {
                    TreeMap<Long, double[]> old = WhyStore.parse(WhyStore.prefs(c).getString("hours", ""), 2), out = new TreeMap<>();
                    for (long h = Math.floorDiv(from.toEpochMilli(), WhyModel.HOUR); h <= Math.floorDiv(now.toEpochMilli(), WhyModel.HOUR); h++) {
                        double[] was = old.get(h);
                        // null: okunamadı, eldeki kalır. Boş: o saatte veri yok.
                        double bpm = pulse == null ? (was == null ? 0 : was[0]) : pulse.getOrDefault(h, 0L);
                        double walked = steps == null ? (was == null ? 0 : was[1]) : steps.getOrDefault(h, 0L);
                        if (bpm > 0 || walked > 0) out.put(h, new double[] {bpm, walked});
                    }
                    WhyStore.put(c, "hours", out);
                    then.run();
                };
                // Toplamı Health Connect verir, aynı adımı iki uygulamadan saymaz. Kaynak onun öncelik listesinde
                // değilse toplam boş gelir: o zaman kayıtlar tek uygulamadan elle toplanır.
                if (has(c, STEPS)) group(StepsRecord.STEPS_COUNT_TOTAL, "adım", null, from, total -> {
                    if (total == null || !total.isEmpty()) withSteps.accept(total);
                    else walked(from, withSteps);
                });
                else withSteps.accept(new HashMap<>());
            };
            if (has(c, HEART)) group(HeartRateRecord.BPM_AVG, "nabız", WhyStore.prefs(c).getString("source", ""), from, withPulse);
            else withPulse.accept(new HashMap<>());
        }
    }
}
