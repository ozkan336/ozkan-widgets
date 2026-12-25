package com.ozkan.widgets.battery;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

import com.ozkan.widgets.sleep.SleepBridge;

/** Yaklaşık 15 dakikada bir veriyi okur, pili ilerletir. Widget ekranda değilse çalışmaz. */
public class BatterySyncJob extends JobService {
    private static final int ID = 7304, NOW = 7305;

    static void ensure(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js == null || js.getPendingJob(ID) != null) return;
        js.schedule(new JobInfo.Builder(ID, new ComponentName(c, BatterySyncJob.class)).setPeriodic(BatteryModel.SLOT).setPersisted(true).build());
    }

    /** İlk okuma iki haftalık veridir: widget alıcısında değil burada yapılır, orada süre kısıtlı. */
    static void now(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js != null) js.schedule(new JobInfo.Builder(NOW, new ComponentName(c, BatterySyncJob.class)).setMinimumLatency(500).setOverrideDeadline(5000).build());
    }

    static void cancel(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js != null) js.cancel(ID);
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        if (!SleepBridge.canReadInBackground(this)) {
            BatteryWidgetProvider.updateAll(this);
            return false;
        }
        BatteryHealth.sync(this, () -> jobFinished(params, false));
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
