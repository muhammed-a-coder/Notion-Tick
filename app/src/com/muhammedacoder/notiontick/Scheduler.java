package com.muhammedacoder.notiontick;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;

import java.util.List;

/**
 * Two jobs. A periodic one keeps the widget fresh without the app being opened,
 * and it is persisted, so it comes back after a phone restart. A one-shot one
 * runs a few seconds after a tick.
 */
final class Scheduler {

    private static final int JOB_PERIODIC = 1001;
    private static final int JOB_NOW = 1002;
    private static final long FIFTEEN_MINUTES = 15L * 60L * 1000L;

    private Scheduler() {
    }

    static void ensure(Context ctx) {
        JobScheduler js = (JobScheduler) ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) return;
        List<JobInfo> pending = js.getAllPendingJobs();
        for (JobInfo job : pending) {
            if (job.getId() == JOB_PERIODIC) return;
        }
        JobInfo job = new JobInfo.Builder(JOB_PERIODIC, new ComponentName(ctx, SyncService.class))
                .setPeriodic(FIFTEEN_MINUTES)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .build();
        js.schedule(job);
    }

    static void syncNow(Context ctx) {
        JobScheduler js = (JobScheduler) ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (js == null) return;
        JobInfo job = new JobInfo.Builder(JOB_NOW, new ComponentName(ctx, SyncService.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setOverrideDeadline(0)
                .setBackoffCriteria(30L * 1000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .build();
        js.schedule(job);
    }
}
