package com.macjim.saleskiosk;

import android.content.Context;

import com.macjim.saleskiosk.core.AppClock;
import com.macjim.saleskiosk.core.SystemAppClock;

/**
 * Manual dependency holder. Created once from {@link KioskApp}.
 * Later steps register repositories here. No Hilt or Dagger.
 */
public final class ServiceLocator {

    private static ServiceLocator instance;

    private final Context appContext;
    private final AppClock clock;

    private ServiceLocator(Context context) {
        this.appContext = context.getApplicationContext();
        this.clock = new SystemAppClock();
    }

    public static void init(Context context) {
        if (instance == null) {
            instance = new ServiceLocator(context.getApplicationContext());
        }
    }

    public static ServiceLocator get() {
        if (instance == null) {
            throw new IllegalStateException("ServiceLocator.init was not called");
        }
        return instance;
    }

    public Context appContext() {
        return appContext;
    }

    public AppClock clock() {
        return clock;
    }
}
