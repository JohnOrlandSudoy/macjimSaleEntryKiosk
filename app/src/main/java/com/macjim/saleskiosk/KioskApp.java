package com.macjim.saleskiosk;

import android.app.Application;

import com.macjim.saleskiosk.data.db.PinSeed;
import com.macjim.saleskiosk.sync.NetworkWatcher;
import com.macjim.saleskiosk.sync.PullWorker;
import com.macjim.saleskiosk.sync.SyncScheduler;

public class KioskApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        ServiceLocator.init(this);
        ServiceLocator locator = ServiceLocator.get();
        // Single-thread diskIO: seed runs before lock PIN verify queued later on the same executor.
        locator.executors().diskIO().execute(() -> {
            try {
                PinSeed.ensureDefaults(locator.database().settingDao());
            } catch (RuntimeException ignored) {
                // Lock screen surfaces storage errors.
            }
        });
        try {
            PullWorker.schedule(this);
            SyncScheduler.schedule(this);
            NetworkWatcher.start(this);
        } catch (RuntimeException ignored) {
            // A pull can wait. Opening the kiosk does not.
        }
    }
}
