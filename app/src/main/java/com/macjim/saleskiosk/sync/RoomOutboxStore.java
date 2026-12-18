package com.macjim.saleskiosk.sync;

import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.data.db.entity.OutboxBatchEntity;
import com.macjim.saleskiosk.data.db.entity.SettingEntity;

/** Room side of a push. Step A4 will apply validate-sales results here. */
public final class RoomOutboxStore implements OutboxSync.Store {

    private final AppDatabase db;

    public RoomOutboxStore(AppDatabase db) {
        this.db = db;
    }

    @Override
    public void releaseSending() {
        db.outboxDao().releaseSending();
    }

    @Override
    public OutboxBatchEntity claim(long now) {
        return db.runInTransaction(() -> {
            OutboxBatchEntity row = db.outboxDao().nextDue(now);
            if (row == null) {
                return null;
            }
            row.state = OutboxSync.SENDING;
            db.outboxDao().update(row);
            return row;
        });
    }

    @Override
    public void update(OutboxBatchEntity row) {
        db.outboxDao().update(row);
    }

    @Override
    public void markAuthRequired() {
        db.settingDao().put(new SettingEntity(SettingKeys.AUTH_REQUIRED, "true"));
    }

    @Override
    public void clearAuthRequired() {
        db.settingDao().put(new SettingEntity(SettingKeys.AUTH_REQUIRED, "false"));
    }
}
