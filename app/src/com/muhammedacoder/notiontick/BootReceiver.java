package com.muhammedacoder.notiontick;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** After a restart or an update the jobs come back on their own; this just gets the first sync going. */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        Scheduler.ensure(context);
        Scheduler.syncNow(context);
    }
}
