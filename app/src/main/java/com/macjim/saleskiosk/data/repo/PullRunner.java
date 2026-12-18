package com.macjim.saleskiosk.data.repo;

import com.macjim.saleskiosk.core.AppClock;
import com.macjim.saleskiosk.core.Result;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.data.db.entity.SettingEntity;

/**
 * Local bootstrap only after the old kiosk pull was removed.
 * Joy promo-list sync is Step A2; day-statuses is Step A5.
 */
public final class PullRunner {

    private final AppDatabase database;
    private final AppClock clock;
    private final ConfigRepository config;
    private final ItemRepository items;

    public PullRunner(AppDatabase database, AppClock clock) {
        this.database = database;
        this.clock = clock;
        this.config = new ConfigRepository(database);
        this.items = new ItemRepository(database);
    }

    public Result<String> run() {
        try {
            Result<Boolean> configResult = config.pull();
            if (!configResult.isOk()) {
                return Result.fail(configResult.error);
            }
            items.ensureSamples();
            long now = clock.nowManila().toInstant().toEpochMilli();
            database.settingDao().put(new SettingEntity(SettingKeys.LAST_PULL_AT, Long.toString(now)));
            return Result.ok("ok");
        } catch (RuntimeException e) {
            return Result.fail("storage");
        }
    }
}
