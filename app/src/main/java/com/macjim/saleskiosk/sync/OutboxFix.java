package com.macjim.saleskiosk.sync;

import com.macjim.saleskiosk.core.StatusMachine;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.entity.AuditLogEntity;
import com.macjim.saleskiosk.data.db.entity.BusinessDayEntity;
import com.macjim.saleskiosk.data.db.entity.OutboxBatchEntity;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;

import java.util.List;

/** Clears one rejected validate-sales outbox row so the next submit uses a new key. */
public final class OutboxFix {

    private OutboxFix() {
    }

    /** @return false when pending promos could not be moved. The outbox row stays. */
    public static boolean apply(AppDatabase db, OutboxBatchEntity row, long now) {
        if (row == null) {
            return false;
        }
        for (String code : SyncApply.split(row.promoCodes)) {
            PromoDayEntity entity = db.promoDayDao().get(row.businessDate, code);
            if (entity == null || !StatusMachine.PENDING.equals(entity.status)) {
                continue;
            }
            StatusMachine.Day day = new StatusMachine.Day();
            day.status = entity.status;
            day.locked = entity.locked;
            day.closed = entity.closed;
            day.closedAt = entity.closedAt;
            String error = StatusMachine.fix(day, true);
            if (error != null) {
                return false;
            }
            entity.status = day.status;
            entity.locked = day.locked;
            entity.closed = day.closed;
            entity.closedAt = day.closedAt;
            entity.outboxId = null;
            entity.updatedAt = now;
            db.promoDayDao().applyServer(entity);
        }
        BusinessDayEntity business = db.businessDayDao().get(row.businessDate);
        if (business != null) {
            business.kioskSubmitStatus = null;
            business.submitError = null;
            db.businessDayDao().upsert(business);
        }
        db.outboxDao().delete(row.idempotencyKey);
        AuditLogEntity audit = new AuditLogEntity();
        audit.at = now;
        audit.type = "FIX";
        audit.detail = row.businessDate + " " + row.promoCodes;
        db.auditDao().insert(audit);
        return true;
    }
}