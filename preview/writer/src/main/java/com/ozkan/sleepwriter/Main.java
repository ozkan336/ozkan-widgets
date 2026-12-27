package com.ozkan.sleepwriter;

import android.app.Activity;
import android.health.connect.*;
import android.health.connect.datatypes.*;
import android.os.*;
import android.util.Log;
import java.time.*;
import java.util.*;

/** Test: paket adına göre Fitbit ya da Health Sync gibi yazar. */
public class Main extends Activity {
    static Metadata meta() { return new Metadata.Builder().build(); }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        android.content.SharedPreferences hold = getSharedPreferences("t", 0);
        if (getIntent().getBooleanExtra("skip", false)) hold.edit().putBoolean("hold", true).commit();
        else if (hold.getBoolean("hold", false)) { hold.edit().putBoolean("hold", false).commit(); Log.i("SLEEPTEST", "bekletildi"); return; }
        boolean fitbit = getPackageName().contains("fitbit");
        ZoneId z = ZoneId.systemDefault(); Instant now = Instant.now(); Random rnd = new Random(1);
        List<android.health.connect.datatypes.Record> out = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            Instant start = LocalDate.now(z).minusDays(i).atTime(0, 30).atZone(z).toInstant();
            int asleep = fitbit ? 400 + rnd.nextInt(90) : 600; // Health Sync'in uykusu alınmamalı
            Instant end = start.plusSeconds(asleep * 60L), mid = start.plusSeconds(asleep * 36L);
            if (end.isBefore(now) && (i > 0 || !getIntent().getBooleanExtra("skip", false))) out.add(new SleepSessionRecord.Builder(meta(), start, end).setStages(List.of(
                new SleepSessionRecord.Stage(start, mid, SleepSessionRecord.StageType.STAGE_TYPE_SLEEPING_LIGHT),
                new SleepSessionRecord.Stage(mid, end, SleepSessionRecord.StageType.STAGE_TYPE_SLEEPING_REM))).build());
            Instant night = start.plusSeconds(7200);
            for (int k = 0; k < 6; k++) out.add(new HeartRateVariabilityRmssdRecord.Builder(meta(), night.plusSeconds(k * 300), (fitbit ? 30 : 50) + rnd.nextInt(10)).build());
            out.add(new RestingHeartRateRecord.Builder(meta(), night, (fitbit ? 62 : 55) + rnd.nextInt(4)).build());
            if (!fitbit) for (int h = 10; h < 23; h++) { Instant t = LocalDate.now(z).minusDays(i).atTime(h, 5).atZone(z).toInstant(); if (t.isBefore(now)) out.add(new HeartRateVariabilityRmssdRecord.Builder(meta(), t, 40 + rnd.nextInt(12)).build()); }
        }
        Instant hour = Instant.ofEpochSecond(now.getEpochSecond() / 3600 * 3600);
        for (int h = fitbit ? 1 : 2; h < 14 * 24; h++) { // Huawei bir saat geriden gelir
            Instant t = hour.minusSeconds(h * 3600L); ZonedDateTime l = t.atZone(z); boolean up = l.getHour() >= 8, sport = l.getHour() == 11 && l.getDayOfMonth() % 2 == LocalDate.now(z).getDayOfMonth() % 2;
            List<HeartRateRecord.HeartRateSample> beats = new ArrayList<>();
            for (int k = 0; k < 12; k++) beats.add(new HeartRateRecord.HeartRateSample(sport ? 128 : up ? 70 + rnd.nextInt(12) : 56, t.plusSeconds(k * 300)));
            out.add(new HeartRateRecord.Builder(meta(), t, t.plusSeconds(3500), beats).build());
            if (up && fitbit) out.add(new StepsRecord.Builder(meta(), t, t.plusSeconds(3500), sport ? 1500 : 60 + rnd.nextInt(h % 5 == 0 ? 2500 : 200)).build());
        }
        getSystemService(HealthConnectManager.class).insertRecords(out, getMainExecutor(), new OutcomeReceiver<InsertRecordsResponse, HealthConnectException>() {
            public void onResult(InsertRecordsResponse r) { Log.i("SLEEPTEST", "yazildi " + r.getRecords().size()); }
            public void onError(HealthConnectException e) { Log.e("SLEEPTEST", "yazilamadi", e); }
        });
    }
}
