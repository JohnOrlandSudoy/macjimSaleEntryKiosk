package com.macjim.saleskiosk;

import android.app.Application;

import com.macjim.saleskiosk.sync.PullWorker;

public class KioskApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        ServiceLocator.init(this);
        try {
            PullWorker.schedule(this);
        } catch (RuntimeException ignored) {
            // A pull can wait. Opening the kiosk does not.
        }
    }
}
