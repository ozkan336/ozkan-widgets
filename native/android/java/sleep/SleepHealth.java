package com.ozkan.widgets.sleep;

import android.content.Context;
import android.content.pm.PackageManager;
import android.health.connect.HealthConnectException;
import android.health.connect.HealthConnectManager;
import android.health.connect.ReadRecordsRequestUsingFilters;
import android.health.connect.ReadRecordsResponse;
import android.health.connect.TimeInstantRangeFilter;
import android.health.connect.datatypes.SleepSessionRecord;
import android.os.Build;
import android.os.OutcomeReceiver;
import android.util.Log;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.Executor;

/** Health Connect'ten (Android 14+, sistemin kendi API'si) son gecelerin uykusunu okur. Hiçbir yere göndermez. */
final class SleepHealth {
    private SleepHealth() {}

    static final String READ_SLEEP = "android.permission.health.READ_SLEEP";
    static final String READ_BACKGROUND = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND";
    private static final String TAG = "SleepHealth";
    /** Bundan kısa toplam, gece takılmamış bilekliktir: gece yok sayılır. */
    private static final int SHORTEST = 120;

    interface Done {
        /** changed: gece verisi değişti. ok: okuma başarılı. */
        void done(boolean ok, boolean changed);
    }

    static boolean supported() {
        return Build.VERSION.SDK_INT >= 34;
    }

    static boolean canRead(Context c) {
        return supported() && c.checkSelfPermission(READ_SLEEP) == PackageManager.PERMISSION_GRANTED;
    }

    static boolean canReadInBackground(Context c) {
        return canRead(c) && c.checkSelfPermission(READ_BACKGROUND) == PackageManager.PERMISSION_GRANTED;
    }

    /** Okur, saklar, widget'ları yeniler. done her durumda bir kez, ana iş parçacığında çağrılır. */
    static void sync(Context context, Done done) {
        Context c = context.getApplicationContext();
        if (!canRead(c)) {
            SleepStore.save(c, supported() ? SleepStore.NO_PERMISSION : SleepStore.UNSUPPORTED, null);
            SleepWidgetProvider.updateAll(c);
            done.done(false, false);
            return;
        }
        try {
            Api34.read(c, c.getMainExecutor(), done);
        } catch (RuntimeException e) {
            fail(c, e, done);
        }
    }

    /** Okunamadıysa eldeki geceler kalır, sadece ekran tazelenir. */
    private static void fail(Context c, Exception e, Done done) {
        Log.w(TAG, "Health Connect okunamadı", e);
        SleepStore.trace(c, 0, "", e instanceof HealthConnectException ? "kod " + ((HealthConnectException) e).getErrorCode() : e.getClass().getSimpleName());
        if (SleepStore.raw(c).isEmpty()) SleepStore.save(c, SleepStore.READ_ERROR, null);
        SleepWidgetProvider.updateAll(c);
        done.done(false, false);
    }

    static final class Session {
        final String source;
        final Instant start, end;
        final int asleep;

        Session(String source, Instant start, Instant end, int asleep) {
            this.source = source;
            this.start = start;
            this.end = end;
            this.asleep = asleep;
        }
    }

    /**
     * Oturumları kalkılan güne göre toplar. Aynı geceyi birden çok uygulama yazmışsa Fitbit'inki,
     * o yoksa en uzun olan sayılır; iki uygulamanın süresi asla toplanmaz.
     */
    static Map<Long, SleepStore.Night> nightsOf(List<Session> sessions, ZoneId zone) {
        return nightsOf(sessions, zone, null);
    }

    /** fitbitDays: verisi Fitbit'ten gelen günler buraya da yazılır ("Yorgun musun?" sadece onları kullanır). */
    static Map<Long, SleepStore.Night> nightsOf(List<Session> sessions, ZoneId zone, java.util.Set<Long> fitbitDays) {
        Map<Long, Map<String, List<Session>>> days = new TreeMap<>();
        for (Session s : sessions) {
            ZonedDateTime end = s.end.atZone(zone);
            long day = end.toLocalDate().toEpochDay() + (end.getHour() >= 20 ? 1 : 0);
            List<Session> list = days.computeIfAbsent(day, k -> new HashMap<>()).computeIfAbsent(s.source, k -> new ArrayList<>());
            Session clash = null;
            for (Session o : list) if (o.start.isBefore(s.end) && s.start.isBefore(o.end)) clash = o;
            if (clash != null && clash.asleep >= s.asleep) continue;
            if (clash != null) list.remove(clash);
            list.add(s);
        }
        Map<Long, SleepStore.Night> out = new TreeMap<>();
        for (Map.Entry<Long, Map<String, List<Session>>> day : days.entrySet()) {
            SleepStore.Night best = null;
            boolean bestFitbit = false;
            for (Map.Entry<String, List<Session>> source : day.getValue().entrySet()) {
                int asleep = 0;
                Session main = null;
                for (Session s : source.getValue()) {
                    asleep += s.asleep;
                    if (main == null || s.asleep > main.asleep) main = s;
                }
                if (main == null || asleep < SHORTEST) continue;
                boolean fitbit = source.getKey().contains("fitbit");
                if (best != null && (bestFitbit && !fitbit || bestFitbit == fitbit && best.asleep >= asleep)) continue;
                ZonedDateTime wake = main.end.atZone(zone);
                int awake = (int) Math.max(0, Duration.between(main.start, main.end).toMinutes() - main.asleep);
                best = new SleepStore.Night(asleep, wake.getHour() * 60 + wake.getMinute(), awake);
                bestFitbit = fitbit;
            }
            if (best != null) out.put(day.getKey(), best);
            if (best != null && bestFitbit && fitbitDays != null) fitbitDays.add(day.getKey());
        }
        return out;
    }

    /** Android 14 sınıflarına dokunan her şey burada: eski telefonda bu sınıf hiç yüklenmez. */
    private static final class Api34 {
        static void read(Context c, Executor main, Done done) {
            HealthConnectManager health = c.getSystemService(HealthConnectManager.class);
            if (health == null) {
                fail(c, new IllegalStateException("HealthConnectManager yok"), done);
                return;
            }
            ZoneId zone = ZoneId.systemDefault();
            Instant from = LocalDate.now(zone).minusDays(SleepStore.NIGHTS + 2).atStartOfDay(zone).toInstant();
            ReadRecordsRequestUsingFilters<SleepSessionRecord> request = new ReadRecordsRequestUsingFilters.Builder<>(SleepSessionRecord.class)
                .setTimeRangeFilter(new TimeInstantRangeFilter.Builder().setStartTime(from).setEndTime(Instant.now().plusSeconds(60)).build())
                .setPageSize(1000)
                .build();
            health.readRecords(request, main, new OutcomeReceiver<ReadRecordsResponse<SleepSessionRecord>, HealthConnectException>() {
                @Override
                public void onResult(ReadRecordsResponse<SleepSessionRecord> response) {
                    try {
                        List<Session> sessions = new ArrayList<>();
                        for (SleepSessionRecord r : response.getRecords()) sessions.add(session(r));
                        TreeSet<Long> fitbitDays = new TreeSet<>();
                        Map<Long, SleepStore.Night> nights = nightsOf(sessions, zone, fitbitDays);
                        SleepStore.fitbitDays(c, fitbitDays);
                        Session last = null;
                        for (Session s : sessions) if (s.source.contains("fitbit") && (last == null || s.end.isAfter(last.end))) last = s;
                        if (last != null) SleepStore.fitbitLast(c, last.source, last.end.toEpochMilli());
                        TreeSet<String> sources = new TreeSet<>();
                        for (Session s : sessions) sources.add(s.source.contains("fitbit") ? "Google Health" : s.source);
                        SleepStore.trace(c, sessions.size(), String.join(", ", sources), "");
                        String before = SleepStore.raw(c);
                        SleepStore.save(c, SleepStore.OK, nights);
                        SleepWidgetProvider.updateAll(c);
                        done.done(true, !before.equals(SleepStore.raw(c)));
                    } catch (RuntimeException e) {
                        fail(c, e, done);
                    }
                }

                @Override
                public void onError(HealthConnectException e) {
                    fail(c, e, done);
                }
            });
        }

        private static Session session(SleepSessionRecord r) {
            long asleep = 0;
            for (SleepSessionRecord.Stage s : r.getStages()) {
                switch (s.getType()) {
                    case SleepSessionRecord.StageType.STAGE_TYPE_SLEEPING:
                    case SleepSessionRecord.StageType.STAGE_TYPE_SLEEPING_LIGHT:
                    case SleepSessionRecord.StageType.STAGE_TYPE_SLEEPING_DEEP:
                    case SleepSessionRecord.StageType.STAGE_TYPE_SLEEPING_REM:
                        asleep += Duration.between(s.getStartTime(), s.getEndTime()).getSeconds();
                        break;
                    default:
                        break;
                }
            }
            // Evresi yazılmamış kayıt: oturumun tamamı uyku sayılır.
            if (asleep == 0) asleep = Duration.between(r.getStartTime(), r.getEndTime()).getSeconds();
            String source = r.getMetadata().getDataOrigin().getPackageName();
            return new Session(source == null ? "" : source, r.getStartTime(), r.getEndTime(), Math.round(asleep / 60f));
        }
    }
}
