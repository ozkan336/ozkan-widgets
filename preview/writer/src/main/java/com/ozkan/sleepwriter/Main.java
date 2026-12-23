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
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        int[] asleep = {400, 445, 372, 500, 418, 350, 465, 540, 430, 395, 480, 410, 455, 360};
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
        getSystemService(HealthConnectManager.class).insertRecords(out, getMainExecutor(), new OutcomeReceiver<InsertRecordsResponse, HealthConnectException>() {
            public void onResult(InsertRecordsResponse r) { Log.i("SLEEPTEST", "yazildi " + r.getRecords().size()); }
            public void onError(HealthConnectException e) { Log.e("SLEEPTEST", "yazilamadi", e); }
        });
    }
}
