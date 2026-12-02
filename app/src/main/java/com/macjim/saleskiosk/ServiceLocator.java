package com.macjim.saleskiosk;

import android.content.Context;

import com.macjim.saleskiosk.core.AppClock;
import com.macjim.saleskiosk.core.AppExecutors;
import com.macjim.saleskiosk.core.SystemAppClock;
import com.macjim.saleskiosk.data.api.ApiClient;
import com.macjim.saleskiosk.data.api.DeviceTokenStore;
import com.macjim.saleskiosk.data.api.KioskApi;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.data.repo.ConfigRepository;
import com.macjim.saleskiosk.data.repo.ItemRepository;
import com.macjim.saleskiosk.data.repo.PinRepository;
import com.macjim.saleskiosk.data.repo.PullRunner;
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
    private KioskApi api;
    private ConfigRepository config;
    private ItemRepository items;
    private PullRunner pull;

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

    /** The next {@link #api()} rebuilds from the saved base URL. */
    public void resetApi() {
        api = null;
        config = null;
        items = null;
        pull = null;
    }

    public KioskApi api() {
        if (api == null) {
            String base = "";
            try {
                String stored = database().settingDao().get(SettingKeys.API_BASE_URL);
                if (stored != null) {
                    base = stored;
                }
            } catch (RuntimeException ignored) {
                base = "";
            }
            api = ApiClient.create(appContext, new DeviceTokenStore(appContext), () -> {
                try {
                    String id = database().settingDao().get(SettingKeys.DEVICE_ID);
                    return id == null ? "" : id;
                } catch (RuntimeException e) {
                    return "";
                }
            }, base);
        }
        return api;
    }

    public ConfigRepository config() {
        if (config == null) {
            config = new ConfigRepository(api(), database());
        }
        return config;
    }

    public ItemRepository items() {
        if (items == null) {
            items = new ItemRepository(api(), database());
        }
        return items;
    }

    public PullRunner pull() {
        if (pull == null) {
            pull = new PullRunner(api(), database(), clock);
        }
        return pull;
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
