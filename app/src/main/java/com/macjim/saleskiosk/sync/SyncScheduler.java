package com.macjim.saleskiosk.sync;

import android.content.Context;

import androidx.work.Constraints;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

/** Queues the unique push work. The worker does not POST until the next step. */
public final class SyncScheduler {

    public static final String PUSH = "push";

    private SyncScheduler() {
    }

    public static void enqueue(Context context) {
        if (context == null) {
            return;
        }
        Constraints connected = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();
        OneTimeWorkRequest work = new OneTimeWorkRequest.Builder(SyncWorker.class)
                .setConstraints(connected)
                .build();
        WorkManager.getInstance(context).enqueueUniqueWork(PUSH, ExistingWorkPolicy.KEEP, work);
    }
}
