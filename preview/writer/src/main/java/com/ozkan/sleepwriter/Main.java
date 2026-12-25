package com.ozkan.sleepwriter;

import android.app.Activity;
import android.health.connect.*;
import android.health.connect.datatypes.*;
import android.os.*;
import android.util.Log;
import java.time.*;
import java.util.*;

/** Test: son 14 geceye uyku kaydı yazar (evreli, aralarda 20 dk uyanık). */
public class Main extends Activity {
    static Metadata meta() { return new Metadata.Builder().build(); }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        int[] asleep = {400, 445, 372, 500, 418, 350, 465, 540, 430, 395, 480, 410, 455, 360};
        boolean huawei = getPackageName().contains("healthsync"); if (huawei) for (int i = 0; i < asleep.length; i++) asleep[i] = 230;
        ZoneId z = ZoneId.systemDefault();
        List<android.health.connect.datatypes.Record> out = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            Instant start = LocalDate.now(z).minusDays(i).atTime(0, 30).atZone(z).toInstant(), mid = start.plusSeconds(200 * 60), again = mid.plusSeconds(20 * 60), end = again.plusSeconds((asleep[i] - 200) * 60L);
            if (end.isAfter(Instant.now())) { long shift = Duration.between(Instant.now(), end).getSeconds() + 60; start = start.minusSeconds(shift); mid = mid.minusSeconds(shift); again = again.minusSeconds(shift); end = end.minusSeconds(shift); }
            out.add(new SleepSessionRecord.Builder(new Metadata.Builder().build(), start, end).setStages(List.of(
                new SleepSessionRecord.Stage(start, mid, SleepSessionRecord.StageType.STAGE_TYPE_SLEEPING_LIGHT),
                new SleepSessionRecord.Stage(mid, again, SleepSessionRecord.StageType.STAGE_TYPE_AWAKE),
                new SleepSessionRecord.Stage(again, end, SleepSessionRecord.StageType.STAGE_TYPE_SLEEPING_REM))).build());
        }
        Random rnd = new Random(1);
        for (int i = 0; i < 25; i++) {
            Instant night = LocalDate.now(z).minusDays(i).atTime(3, 0).atZone(z).toInstant();
            if (night.isAfter(Instant.now())) continue;
            for (int k = 0; k < 6; k++) out.add(new HeartRateVariabilityRmssdRecord.Builder(meta(), night.plusSeconds(k * 300), (huawei ? 30 : 60) + rnd.nextInt(10)).build());
            out.add(new RestingHeartRateRecord.Builder(meta(), night, (huawei ? i == 0 ? 75 : 58 : 48) + rnd.nextInt(3)).build());
        }
        Instant hour = Instant.ofEpochSecond(Instant.now().getEpochSecond() / 3600 * 3600);
        for (int h = 1; h < 14 * 24; h++) {
            Instant t = hour.minusSeconds(h * 3600L); int clock = t.atZone(z).getHour(); boolean up = clock >= 9;
            List<HeartRateRecord.HeartRateSample> beats = new ArrayList<>();
            for (int k = 0; k < 4; k++) beats.add(new HeartRateRecord.HeartRateSample(up ? 72 + rnd.nextInt(14) : 56, t.plusSeconds(k * 900)));
            out.add(new HeartRateRecord.Builder(meta(), t, t.plusSeconds(3500), beats).build());
            if (up && huawei) out.add(new HeartRateVariabilityRmssdRecord.Builder(meta(), t.plusSeconds(600), 28 + rnd.nextInt(8)).build());
            if (up && !huawei) out.add(new StepsRecord.Builder(meta(), t, t.plusSeconds(3500), 20 + rnd.nextInt(h > 3 && h % 5 == 0 ? 3000 : 90)).build());
        }
        getSystemService(HealthConnectManager.class).insertRecords(out, getMainExecutor(), new OutcomeReceiver<InsertRecordsResponse, HealthConnectException>() {
            public void onResult(InsertRecordsResponse r) { Log.i("SLEEPTEST", getPackageName() + " yazildi " + r.getRecords().size()); }
            public void onError(HealthConnectException e) { Log.e("SLEEPTEST", "yazilamadi", e); }
        });
    }
}
