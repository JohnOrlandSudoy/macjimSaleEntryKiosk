package com.macjim.saleskiosk.sync;

import android.content.Context;

import java.util.concurrent.TimeUnit;

import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

/** Queues the unique push work. Retries wait, then run the same stored batch again. */
public final class SyncScheduler {

    public static final String PUSH = "push";
    public static final String PERIODIC = "push-periodic";

    private SyncScheduler() {
    }

    public static void schedule(Context context) {
        if (context == null) {
            return;
        }
        PeriodicWorkRequest periodic = new PeriodicWorkRequest.Builder(SyncWorker.class, 15, TimeUnit.MINUTES)
                .setConstraints(connected())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build();
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC, ExistingPeriodicWorkPolicy.KEEP, periodic);
        enqueue(context);
    }

    public static void enqueue(Context context) {
        if (context == null) {
            return;
        }
        OneTimeWorkRequest work = request(0);
        WorkManager.getInstance(context).enqueueUniqueWork(PUSH, ExistingWorkPolicy.KEEP, work);
    }

    /** Chains a delayed push after the worker that is still running. */
    public static void enqueueAfter(Context context, long delayMs) {
        if (context == null) {
            return;
        }
        OneTimeWorkRequest work = request(Math.max(0L, delayMs));
        WorkManager.getInstance(context).enqueueUniqueWork(PUSH, ExistingWorkPolicy.APPEND, work);
    }

    private static OneTimeWorkRequest request(long delayMs) {
        OneTimeWorkRequest.Builder builder = new OneTimeWorkRequest.Builder(SyncWorker.class)
                .setConstraints(connected())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS);
        if (delayMs > 0) {
            builder.setInitialDelay(delayMs, TimeUnit.MILLISECONDS);
        }
        return builder.build();
    }

    private static Constraints connected() {
        return new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();
    }
}
