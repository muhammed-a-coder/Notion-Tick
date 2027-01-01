package com.muhammedacoder.notiontick;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.content.Context;

/** Runs a sync off the main thread and asks the system to retry if it did not finish. */
public class SyncService extends JobService {

    @Override
    public boolean onStartJob(final JobParameters params) {
        final Context ctx = getApplicationContext();
        Thread worker = new Thread(new Runnable() {
            @Override
            public void run() {
                boolean retry = true;
                try {
                    String error = Sync.run(ctx);
                    retry = error != null && (error.startsWith("Offline") || error.contains("waiting")
                            || error.contains("rate") || error.startsWith("Notion said no (5"));
                } catch (Throwable t) {
                    retry = true;
                }
                TickWidget.render(ctx);
                jobFinished(params, retry);
            }
        });
        worker.start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}
