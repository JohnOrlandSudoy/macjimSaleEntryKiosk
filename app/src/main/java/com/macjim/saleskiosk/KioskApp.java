package com.macjim.saleskiosk;

import android.app.Application;

import com.macjim.saleskiosk.sync.NetworkWatcher;
import com.macjim.saleskiosk.sync.PullWorker;
import com.macjim.saleskiosk.sync.SyncScheduler;

public class KioskApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        ServiceLocator.init(this);
        try {
            PullWorker.schedule(this);
            SyncScheduler.schedule(this);
            NetworkWatcher.start(this);
        } catch (RuntimeException ignored) {
            // A pull can wait. Opening the kiosk does not.
        }
    }
}
