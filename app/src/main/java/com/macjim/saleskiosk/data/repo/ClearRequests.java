package com.macjim.saleskiosk.data.repo;

import com.macjim.saleskiosk.data.api.DsrApi;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.entity.AuditLogEntity;
import com.macjim.saleskiosk.data.db.entity.ClearRequestEntity;

import java.util.UUID;

/**
 * Queues a clear-week request locally. Server clear-requests were removed with the kiosk API;
 * Step A5 makes clear week fully local after master PIN.
 */
public final class ClearRequests {

    public static final class Outcome {
        public final String status;
        public final String message;

        public Outcome(String status, String message) {
            this.status = status;
            this.message = message;
        }
    }

    private ClearRequests() {
    }

    public static Outcome request(AppDatabase db, DsrApi api, String weekKey, String reason, long now,
                                  boolean online) {
        ClearRequestEntity row = new ClearRequestEntity();
        row.idempotencyKey = UUID.randomUUID().toString();
        row.weekKey = weekKey == null ? "" : weekKey;
        row.reason = reason == null ? "" : reason.trim();
        row.status = "QUEUED";
        row.createdAt = now;
        row.updatedAt = now;
        db.clearRequestDao().upsert(row);
        audit(db, now, row.weekKey + " QUEUED");
        return new Outcome("QUEUED", null);
    }

    public static Outcome send(AppDatabase db, DsrApi api, ClearRequestEntity row, long now) {
        // No remote clear endpoint on Joy DSR API (A5 is local-only).
        return new Outcome(row.status == null ? "QUEUED" : row.status, null);
    }

    private static void audit(AppDatabase db, long now, String detail) {
        AuditLogEntity entry = new AuditLogEntity();
        entry.at = now;
        entry.type = "CLEAR_WEEK";
        entry.detail = detail;
        db.auditDao().insert(entry);
    }
}
