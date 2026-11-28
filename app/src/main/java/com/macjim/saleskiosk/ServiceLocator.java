package com.macjim.saleskiosk;

import android.content.Context;

import com.macjim.saleskiosk.core.AppClock;
import com.macjim.saleskiosk.core.AppExecutors;
import com.macjim.saleskiosk.core.SystemAppClock;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.repo.PinRepository;
import com.macjim.saleskiosk.kiosk.KioskManager;

/**
 * Manual dependency holder. Created once from {@link KioskApp}.
 * Repositories are added as each step needs them. No Hilt or Dagger.
 */
public final class ServiceLocator {

    private static ServiceLocator instance;

    private final Context appContext;
    private final AppClock clock;
    private final AppExecutors executors;
    private final KioskManager kiosk;
    private AppDatabase database;
    private PinRepository pins;

    private ServiceLocator(Context context) {
        this.appContext = context.getApplicationContext();
        this.clock = new SystemAppClock();
        this.executors = new AppExecutors();
        this.kiosk = new KioskManager(this.appContext);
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

    public AppExecutors executors() {
        return executors;
    }

    public KioskManager kiosk() {
        return kiosk;
    }

    public PinRepository pins() {
        if (pins == null) {
            try {
                AppDatabase db = database();
                pins = new PinRepository(db.settingDao(), db.auditDao(), clock,
                        executors.diskIO(), executors.main());
            } catch (RuntimeException e) {
                pins = PinRepository.unavailable(clock, executors.diskIO(), executors.main());
            }
        }
        return pins;
    }

    public AppDatabase database() {
        if (database == null) {
            synchronized (this) {
                if (database == null) {
                    database = AppDatabase.create(appContext);
                }
            }
        }
        return database;
    }
}
