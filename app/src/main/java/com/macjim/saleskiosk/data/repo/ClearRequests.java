package com.macjim.saleskiosk.data.repo;

import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.data.api.ApiClient;
import com.macjim.saleskiosk.data.api.KioskApi;
import com.macjim.saleskiosk.data.api.dto.ApiErrorResponse;
import com.macjim.saleskiosk.data.api.dto.ClearRequest;
import com.macjim.saleskiosk.data.api.dto.ClearResponse;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.data.db.entity.AuditLogEntity;
import com.macjim.saleskiosk.data.db.entity.ClearRequestEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;

import java.io.IOException;
import java.util.UUID;

import retrofit2.Response;

/** Asks the server to clear a week. Offline, the request stays queued. Nothing is deleted until approved. */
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

    public static Outcome request(AppDatabase db, KioskApi api, String weekKey, String reason, long now,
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
        if (!online) {
            return new Outcome("QUEUED", null);
        }
        return send(db, api, row, now);
    }

    public static Outcome send(AppDatabase db, KioskApi api, ClearRequestEntity row, long now) {
        StoreConfigEntity store = db.configDao().getStore();
        String storeCode = store == null ? "" : store.storeCode;
        String device = db.settingDao().get(SettingKeys.DEVICE_ID);
        ClearRequest body = new ClearRequest();
        body.idempotencyKey = row.idempotencyKey;
        body.deviceId = device == null ? "" : device;
        body.requestedAt = BusinessDates.isoOffset(row.createdAt);
        body.masterPinVerified = true;
        body.reason = row.reason;
        try {
            Response<ClearResponse> response = api.clearWeek(storeCode, row.weekKey, row.idempotencyKey, body).execute();
            if (response.isSuccessful() && response.body() != null) {
                row.requestId = response.body().requestId;
                row.status = response.body().status == null ? "PENDING_APPROVAL" : response.body().status;
                row.updatedAt = now;
                db.clearRequestDao().upsert(row);
                if ("APPROVED".equals(row.status)) {
                    ClearArchive.apply(db, row.weekKey, now);
                }
                return new Outcome(row.status, null);
            }
            if (response.code() == 400 || response.code() == 403 || response.code() == 404 || response.code() == 422) {
                row.status = "REJECTED";
                row.updatedAt = now;
                db.clearRequestDao().upsert(row);
                return new Outcome("REJECTED", message(response));
            }
            return new Outcome("QUEUED", null);
        } catch (IOException e) {
            return new Outcome("QUEUED", null);
        }
    }

    private static String message(Response<ClearResponse> response) {
        try {
            String raw = response.errorBody() == null ? "" : response.errorBody().string();
            ApiErrorResponse error = raw.isEmpty() ? null : ApiClient.gson().fromJson(raw, ApiErrorResponse.class);
            if (error != null && error.error != null && error.error.message != null) {
                return error.error.message;
            }
        } catch (IOException | RuntimeException ignored) {
            return "";
        }
        return "";
    }

    private static void audit(AppDatabase db, long now, String detail) {
        AuditLogEntity audit = new AuditLogEntity();
        audit.at = now;
        audit.type = "CLEAR_WEEK";
        audit.detail = detail;
        db.auditDao().insert(audit);
    }
}
