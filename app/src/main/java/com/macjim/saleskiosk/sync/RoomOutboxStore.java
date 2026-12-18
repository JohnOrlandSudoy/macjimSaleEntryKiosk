package com.macjim.saleskiosk.sync;

import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.core.StatusMachine;
import com.macjim.saleskiosk.data.api.dto.ValidateSalesResponse;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.PromoDayWithTotals;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.data.db.entity.AuditLogEntity;
import com.macjim.saleskiosk.data.db.entity.BusinessDayEntity;
import com.macjim.saleskiosk.data.db.entity.OutboxBatchEntity;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;
import com.macjim.saleskiosk.data.db.entity.SettingEntity;

import java.time.LocalDate;
import java.util.List;

/** Room side of validate-sales push and day submit state. */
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
    public void markAccepted(OutboxBatchEntity row, ValidateSalesResponse response, String responseJson, long now) {
        db.runInTransaction(() -> {
            String batchId = response == null ? null : response.storeCode + ":" + row.businessDate;
            SyncApply.applyItemHints(db, row.businessDate, response);
            lockDaySent(row.businessDate, DaySubmitStatus.SUBMITTED, null, batchId, now);
            BusinessDayEntity day = ensureDay(row.businessDate);
            SyncApply.applyPortalFields(day, response);
            day.submitError = null;
            db.businessDayDao().upsert(day);
            db.settingDao().put(new SettingEntity(SettingKeys.LAST_SUCCESS_POST_AT,
                    BusinessDates.isoOffset(now)));
            row.state = OutboxSync.ACCEPTED;
            row.batchId = batchId;
            row.responseJson = responseJson;
            row.acceptedAt = now;
            row.lastHttp = 201;
            row.lastError = null;
            db.outboxDao().update(row);
            audit(now, "SUBMITTED", row.businessDate);
            return null;
        });
    }

    @Override
    public void markSubmittedElsewhere(OutboxBatchEntity row, String message, String responseJson, long now) {
        db.runInTransaction(() -> {
            lockDaySent(row.businessDate, DaySubmitStatus.SUBMITTED_ELSEWHERE, message, null, now);
            BusinessDayEntity day = ensureDay(row.businessDate);
            day.submitError = message;
            db.businessDayDao().upsert(day);
            finishTerminal(row, responseJson, now, 409, message);
            audit(now, "SUBMITTED_ELSEWHERE", row.businessDate + " " + message);
            return null;
        });
    }

    @Override
    public void markPortalLocked(OutboxBatchEntity row, String message, String responseJson, long now) {
        db.runInTransaction(() -> {
            lockDaySent(row.businessDate, DaySubmitStatus.SUBMITTED, message, null, now);
            BusinessDayEntity day = ensureDay(row.businessDate);
            day.submitError = message;
            db.businessDayDao().upsert(day);
            finishTerminal(row, responseJson, now, 409, message);
            audit(now, "PORTAL_LOCKED", row.businessDate + " " + message);
            return null;
        });
    }

    @Override
    public void markValidationRejected(OutboxBatchEntity row, String message, String responseJson, long now) {
        db.runInTransaction(() -> {
            unlockDayRejected(row.businessDate, message, now);
            row.state = OutboxSync.NEEDS_ATTENTION;
            row.responseJson = responseJson;
            row.lastHttp = 400;
            row.lastError = message;
            db.outboxDao().update(row);
            audit(now, "REJECTED", row.businessDate + " " + message);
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
    public void markAuthRequired() {
        db.settingDao().put(new SettingEntity(SettingKeys.AUTH_REQUIRED, "true"));
    }

    @Override
    public void clearAuthRequired() {
        db.settingDao().put(new SettingEntity(SettingKeys.AUTH_REQUIRED, "false"));
    }

    private void finishTerminal(OutboxBatchEntity row, String responseJson, long now, int http, String message) {
        row.state = OutboxSync.ACCEPTED;
        row.responseJson = responseJson;
        row.acceptedAt = now;
        row.lastHttp = http;
        row.lastError = message;
        db.outboxDao().update(row);
    }

    private void lockDaySent(String date, String kioskStatus, String message, String batchId, long now) {
        BusinessDayEntity day = ensureDay(date);
        day.kioskSubmitStatus = kioskStatus;
        if (message != null) {
            day.submitError = message;
        }
        if (batchId != null) {
            day.batchId = batchId;
        }
        db.businessDayDao().upsert(day);
        List<PromoDayWithTotals> promos = db.promoDayDao().listDay(date);
        if (promos == null) {
            return;
        }
        for (PromoDayWithTotals row : promos) {
            if (row.day == null || row.lineCount < 1) {
                continue;
            }
            db.promoDayDao().markSent(date, row.day.promoCode, batchId, now, null, null);
        }
    }

    private void unlockDayRejected(String date, String message, long now) {
        BusinessDayEntity day = ensureDay(date);
        day.kioskSubmitStatus = DaySubmitStatus.REJECTED;
        day.submitError = message;
        db.businessDayDao().upsert(day);
        List<PromoDayWithTotals> promos = db.promoDayDao().listDay(date);
        if (promos == null) {
            return;
        }
        for (PromoDayWithTotals row : promos) {
            if (row.day == null || !StatusMachine.PENDING.equals(row.day.status)) {
                continue;
            }
            PromoDayEntity entity = row.day;
            entity.status = StatusMachine.CLOSED;
            entity.locked = false;
            entity.closed = true;
            entity.outboxId = null;
            entity.updatedAt = now;
            db.promoDayDao().applyServer(entity);
        }
    }

    private BusinessDayEntity ensureDay(String date) {
        BusinessDayEntity day = db.businessDayDao().get(date);
        if (day == null) {
            day = new BusinessDayEntity();
            day.businessDate = date;
            day.weekKey = week(date);
        }
        return day;
    }

    private void audit(long now, String type, String detail) {
        AuditLogEntity audit = new AuditLogEntity();
        audit.at = now;
        audit.type = type;
        audit.detail = detail == null ? "" : detail;
        db.auditDao().insert(audit);
    }

    private static String week(String date) {
        try {
            return BusinessDates.weekKey(LocalDate.parse(date));
        } catch (RuntimeException e) {
            return "";
        }
    }
}