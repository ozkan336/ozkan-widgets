package com.ozkan.widgets.wave;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

import com.ozkan.widgets.sleep.SleepBridge;

/** Yaklaşık 15 dakikada bir yeni gece geldi mi diye bakar, saatte bir adımları da okur. Dalganın ilerlemesi buna bağlı değildir (WaveWidgetProvider.TICK). */
public class WaveSyncJob extends JobService {
    private static final int ID = 7306, NOW = 7307, SOON = 7308;

    static void ensure(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js == null || js.getPendingJob(ID) != null) return;
        js.schedule(new JobInfo.Builder(ID, new ComponentName(c, WaveSyncJob.class)).setPeriodic(15 * WaveModel.MIN).setPersisted(true).build());
    }

    static void now(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js != null) js.schedule(new JobInfo.Builder(NOW, new ComponentName(c, WaveSyncJob.class)).setMinimumLatency(500).setOverrideDeadline(5000).build());
    }

    /** Google Health açıldı: bir dakika sonra da bak, bizim ekrana dönülmese bile widget yenilensin. */
    static void soon(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js != null) js.schedule(new JobInfo.Builder(SOON, new ComponentName(c, WaveSyncJob.class)).setMinimumLatency(WaveModel.MIN).setOverrideDeadline(2 * WaveModel.MIN).build());
    }

    static void cancel(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js != null) js.cancel(ID);
    }

    /** Kaldırılan pil widget'ından kalan işler ve kayıtlar. */
    static void forgetBattery(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (js != null) {
            js.cancel(7304);
            js.cancel(7305);
        }
        c.deleteSharedPreferences("battery_widget");
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        if (!SleepBridge.canReadInBackground(this)) {
            WaveWidgetProvider.updateAll(this);
            return false;
        }
        WaveHealth.sync(this, false, () -> {
            WaveWidgetProvider.updateAll(this);
            jobFinished(params, false);
        });
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
