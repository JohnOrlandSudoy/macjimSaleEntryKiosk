package com.macjim.saleskiosk;

import android.app.Application;

public class KioskApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        ServiceLocator.init(this);
    }
}
