package com.macjim.saleskiosk.sync;

import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.core.StatusMachine;
import com.macjim.saleskiosk.data.api.dto.BatchResponse;
import com.macjim.saleskiosk.data.api.dto.DayDto;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.data.db.entity.AuditLogEntity;
import com.macjim.saleskiosk.data.db.entity.BusinessDayEntity;
import com.macjim.saleskiosk.data.db.entity.OutboxBatchEntity;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;
import com.macjim.saleskiosk.data.db.entity.SettingEntity;

import java.time.LocalDate;

/** Room side of a push. Server writes go through {@code applyServer} and {@code markSent}. */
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
    public void markAccepted(OutboxBatchEntity row, BatchResponse response, String responseJson, long now) {
        db.runInTransaction(() -> {
            String batchId = response == null ? null : response.batchId;
            boolean differs = false;
            for (SyncApply.Sent sent : SyncApply.sent(row.payloadJson, row.promoCodes, response)) {
                PromoDayEntity entity = db.promoDayDao().get(row.businessDate, sent.promoCode);
                if (entity != null && StatusMachine.PENDING.equals(entity.status)) {
                    db.promoDayDao().markSent(row.businessDate, sent.promoCode, batchId, now,
                            sent.serverTotalCents, sent.serverQty);
                }
                audit(now, "SENT", row.businessDate + " " + sent.promoCode + " " + batchId);
                if (sent.differs) {
                    differs = true;
                    audit(now, "SERVER_TOTAL_DIFF", row.businessDate + " " + sent.promoCode);
                }
            }
            BusinessDayEntity day = db.businessDayDao().get(row.businessDate);
            if (day == null) {
                day = new BusinessDayEntity();
                day.businessDate = row.businessDate;
                day.weekKey = week(row.businessDate);
            }
            day.batchId = batchId;
            db.businessDayDao().upsert(day);
            db.settingDao().put(new SettingEntity(SettingKeys.LAST_SUCCESS_POST_AT,
                    BusinessDates.isoOffset(now)));
            row.state = OutboxSync.ACCEPTED;
            row.batchId = batchId;
            row.responseJson = responseJson;
            row.acceptedAt = now;
            row.lastHttp = 201;
            row.lastError = differs ? OutboxSync.DIFFERS : null;
            db.outboxDao().update(row);
            return null;
        });
    }

    @Override
    public void markAttention(OutboxBatchEntity row, int http, String error, String responseJson) {
        row.state = OutboxSync.NEEDS_ATTENTION;
        row.lastHttp = http;
        row.lastError = error;
        row.responseJson = responseJson;
        db.outboxDao().update(row);
    }

    @Override
    public void applyLocked(OutboxBatchEntity row, DayDto day, long now) {
        db.runInTransaction(() -> {
            String batchId = day == null ? null : day.batchId;
            for (SyncApply.Lock lock : SyncApply.locks(row.promoCodes, day)) {
                PromoDayEntity entity = db.promoDayDao().get(row.businessDate, lock.promoCode);
                if (entity == null) {
                    continue;
                }
                StatusMachine.Day status = copy(entity);
                String error = StatusMachine.promoLocked(status, lock.serverLocked);
                if (error != null) {
                    continue;
                }
                if (lock.serverLocked) {
                    db.promoDayDao().markSent(row.businessDate, lock.promoCode, batchId, now, null, null);
                } else {
                    entity.status = status.status;
                    entity.locked = status.locked;
                    entity.closed = status.closed;
                    entity.updatedAt = now;
                    db.promoDayDao().applyServer(entity);
                }
            }
            return null;
        });
    }

    @Override
    public void markAuthRequired() {
        db.settingDao().put(new SettingEntity(SettingKeys.AUTH_REQUIRED, "true"));
    }

    @Override
    public void clearAuthRequired() {
        db.settingDao().put(new SettingEntity(SettingKeys.AUTH_REQUIRED, "false"));
    }

    private void audit(long now, String type, String detail) {
        AuditLogEntity audit = new AuditLogEntity();
        audit.at = now;
        audit.type = type;
        audit.detail = detail == null ? "" : detail;
        db.auditDao().insert(audit);
    }

    private static StatusMachine.Day copy(PromoDayEntity entity) {
        StatusMachine.Day day = new StatusMachine.Day();
        day.status = entity.status;
        day.locked = entity.locked;
        day.closed = entity.closed;
        day.closedAt = entity.closedAt;
        return day;
    }

    private static String week(String date) {
        try {
            return BusinessDates.weekKey(LocalDate.parse(date));
        } catch (RuntimeException e) {
            return "";
        }
    }
}
