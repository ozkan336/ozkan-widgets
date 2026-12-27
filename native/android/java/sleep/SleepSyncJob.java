package com.ozkan.widgets.sleep;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/** Yaklaşık 15 dakikada bir Health Connect'e bakar. Widget ekranda değilse çalışmaz. */
public class SleepSyncJob extends JobService {
    private static final int ID = 7301, SOON = 7302;
    private static final long EVERY = 15 * 60 * 1000L;

    static void ensure(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js == null || js.getPendingJob(ID) != null) return;
        js.schedule(new JobInfo.Builder(ID, new ComponentName(c, SleepSyncJob.class)).setPeriodic(EVERY).setPersisted(true).build());
    }

    /** Google Health açıldı: bir dakika sonra da bak, bizim ekrana dönülmese bile widget yenilensin. */
    static void soon(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js != null) js.schedule(new JobInfo.Builder(SOON, new ComponentName(c, SleepSyncJob.class)).setMinimumLatency(60_000L).setOverrideDeadline(120_000L).build());
    }

    static void cancel(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js != null) js.cancel(ID);
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        if (!SleepHealth.canReadInBackground(this)) {
            SleepWidgetProvider.updateAll(this);
            return false;
        }
        SleepHealth.sync(this, (ok, changed) -> jobFinished(params, false));
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
