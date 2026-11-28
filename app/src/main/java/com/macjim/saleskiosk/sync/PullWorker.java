package com.macjim.saleskiosk.sync;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;

import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.macjim.saleskiosk.ServiceLocator;

import java.util.concurrent.TimeUnit;

/** Periodic config, item, and day-status pull. The sequence lives in {@code PullRunner}. */
public class PullWorker extends Worker {

    public static final String PERIODIC = "pull";
    public static final String NOW = "pull-now";

    public PullWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    public static void schedule(Context context) {
        Constraints connected = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();
        PeriodicWorkRequest periodic = new PeriodicWorkRequest.Builder(PullWorker.class, 6, TimeUnit.HOURS)
                .setConstraints(connected)
                .build();
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC, ExistingPeriodicWorkPolicy.KEEP, periodic);
        if (online(context)) {
            OneTimeWorkRequest now = new OneTimeWorkRequest.Builder(PullWorker.class)
                    .setConstraints(connected)
                    .build();
            WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.KEEP, now);
        }
    }

    @NonNull
    @Override
    public Result doWork() {
        com.macjim.saleskiosk.core.Result<String> result = ServiceLocator.get().pull().run();
        if (result.isOk()) {
            return Result.success();
        }
        if ("offline".equals(result.error) || "http".equals(result.error)) {
            return Result.retry();
        }
        return Result.failure();
    }

    private static boolean online(Context context) {
        ConnectivityManager manager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (manager == null) {
            return false;
        }
        Network network = manager.getActiveNetwork();
        return network != null;
    }
}
