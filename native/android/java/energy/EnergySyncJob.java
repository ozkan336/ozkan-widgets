package com.ozkan.widgets.energy;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

import com.ozkan.widgets.sleep.SleepBridge;

/** Yaklaşık 15 dakikada bir veriyi okur, eğriyi ilerletir. Widget ekranda değilse çalışmaz. */
public class EnergySyncJob extends JobService {
    private static final int ID = 7302;
    private static final long EVERY = 15 * 60 * 1000L;

    static void ensure(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js == null || js.getPendingJob(ID) != null) return;
        js.schedule(new JobInfo.Builder(ID, new ComponentName(c, EnergySyncJob.class)).setPeriodic(EVERY).setPersisted(true).build());
    }

    static void cancel(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js != null) js.cancel(ID);
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        if (!SleepBridge.canReadInBackground(this)) {
            EnergyWidgetProvider.updateAll(this);
            return false;
        }
        EnergyHealth.sync(this, false, () -> jobFinished(params, false));
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
