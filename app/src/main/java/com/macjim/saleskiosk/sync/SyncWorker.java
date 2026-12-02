package com.macjim.saleskiosk.sync;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.macjim.saleskiosk.ServiceLocator;

import java.util.Random;

/** Posts due outbox rows. A retry keeps the same key and the same stored JSON. */
public class SyncWorker extends Worker {

    public SyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        ServiceLocator locator = ServiceLocator.get();
        long now = locator.clock().nowManila().toInstant().toEpochMilli();
        OutboxSync.Outcome outcome;
        try {
            outcome = OutboxSync.run(new RoomOutboxStore(locator.database()), locator.api(), now, new Random());
        } catch (RuntimeException e) {
            return Result.retry();
        }
        if (outcome.authStopped) {
            return Result.failure();
        }
        if (outcome.retryDelayMs != null) {
            SyncScheduler.enqueueAfter(getApplicationContext(), outcome.retryDelayMs);
        }
        return Result.success();
    }
}
