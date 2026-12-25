package com.ozkan.widgets.why;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.os.PowerManager;

import com.ozkan.widgets.sleep.SleepBridge;

/** Yaklaşık 15 dakikada bir veriyi okur, ekranın açık olup olmadığına bakar, widget'ın zamanı gelen halini çizer. */
public class WhySyncJob extends JobService {
    private static final int ID = 7402, SOON = 7403;
    private static final long EVERY = 15 * 60 * 1000L;

    static void ensure(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js == null || js.getPendingJob(ID) != null) return;
        js.schedule(new JobInfo.Builder(ID, new ComponentName(c, WhySyncJob.class)).setPeriodic(EVERY).setPersisted(true).build());
    }

    /** "Denedin mi" sorusu ve yarım kalan kartlar vaktinde değişsin. */
    static void soon(Context c, long wait) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js != null) js.schedule(new JobInfo.Builder(SOON, new ComponentName(c, WhySyncJob.class)).setMinimumLatency(wait + 3000).setOverrideDeadline(wait + 5 * 60 * 1000L).build());
    }

    static void cancel(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js == null) return;
        js.cancel(ID);
        js.cancel(SOON);
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        if (params.getJobId() == ID) {
            PowerManager power = getSystemService(PowerManager.class);
            if (power != null) WhyStore.screen(this, power.isInteractive());
        }
        if (params.getJobId() == SOON || !SleepBridge.canReadInBackground(this)) {
            WhyWidgetProvider.updateAll(this);
            return false;
        }
        WhyHealth.sync(this, false, () -> jobFinished(params, false));
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
