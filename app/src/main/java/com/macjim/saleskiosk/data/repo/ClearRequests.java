package com.macjim.saleskiosk.data.repo;

import com.macjim.saleskiosk.data.api.DsrApi;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.entity.ClearRequestEntity;

import java.util.UUID;

/**
 * Local clear-week after master PIN. Archives the week's lines on this phone.
 * There is no Joy clear-requests endpoint.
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
        String week = weekKey == null ? "" : weekKey;
        String text = reason == null ? "" : reason.trim();
        ClearArchive.apply(db, week, now, text);
        ClearRequestEntity row = new ClearRequestEntity();
        row.idempotencyKey = UUID.randomUUID().toString();
        row.weekKey = week;
        row.reason = text;
        row.status = "APPROVED";
        row.createdAt = now;
        row.updatedAt = now;
        db.clearRequestDao().upsert(row);
        return new Outcome("APPROVED", null);
    }

    public static Outcome send(AppDatabase db, DsrApi api, ClearRequestEntity row, long now) {
        return new Outcome(row == null || row.status == null ? "APPROVED" : row.status, null);
    }
}
