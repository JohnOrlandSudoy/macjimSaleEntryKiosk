package com.macjim.saleskiosk.data.repo;

import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.entity.AuditLogEntity;
import com.macjim.saleskiosk.data.db.entity.BusinessDayEntity;

import java.time.LocalDate;

/** Deletes one week's local sales after master-PIN clear. The audit log stays. */
public final class ClearArchive {

    private ClearArchive() {
    }

    public static void apply(AppDatabase db, String weekKey, long now) {
        apply(db, weekKey, now, "");
    }

    public static void apply(AppDatabase db, String weekKey, long now, String reason) {
        LocalDate start = BusinessDates.mondayOf(weekKey);
        if (start == null) {
            return;
        }
        LocalDate end = start.plusDays(6);
        for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
            String iso = date.toString();
            db.saleLineDao().deleteForDate(iso);
            db.promoDayDao().deleteForDate(iso);
            BusinessDayEntity day = db.businessDayDao().get(iso);
            if (day != null) {
                day.archived = true;
                db.businessDayDao().upsert(day);
            }
        }
        AuditLogEntity audit = new AuditLogEntity();
        audit.at = now;
        audit.type = "CLEAR_WEEK";
        String detail = weekKey + " LOCAL";
        if (reason != null && !reason.isEmpty()) {
            detail = detail + " · " + reason;
        }
        audit.detail = detail;
        db.auditDao().insert(audit);
    }
}