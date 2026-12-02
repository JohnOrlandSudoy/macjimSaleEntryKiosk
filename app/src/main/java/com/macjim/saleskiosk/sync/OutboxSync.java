package com.macjim.saleskiosk.sync;

import com.google.gson.Gson;
import com.macjim.saleskiosk.data.api.ApiClient;
import com.macjim.saleskiosk.data.api.KioskApi;
import com.macjim.saleskiosk.data.api.dto.ApiErrorResponse;
import com.macjim.saleskiosk.data.api.dto.BatchResponse;
import com.macjim.saleskiosk.data.api.dto.DayDto;
import com.macjim.saleskiosk.data.db.entity.OutboxBatchEntity;

import java.io.IOException;
import java.util.Random;

import okhttp3.MediaType;
import okhttp3.RequestBody;
import retrofit2.Response;

/**
 * Posts each due outbox row. The stored JSON and idempotency key are sent unchanged.
 */
public final class OutboxSync {

    public static final String QUEUED = "QUEUED";
    public static final String SENDING = "SENDING";
    public static final String ACCEPTED = "ACCEPTED";
    public static final String NEEDS_ATTENTION = "NEEDS_ATTENTION";
    public static final String DIFFERS = "Server total differs";

    private static final Object LOCK = new Object();
    private static final MediaType JSON = MediaType.parse("application/json");

    public interface Store {
        void releaseSending();

        OutboxBatchEntity claim(long now);

        void update(OutboxBatchEntity row);

        void markAccepted(OutboxBatchEntity row, BatchResponse response, String responseJson, long now);

        void markAttention(OutboxBatchEntity row, int http, String error, String responseJson);

        void applyLocked(OutboxBatchEntity row, DayDto day, long now);

        void markAuthRequired();

        void clearAuthRequired();
    }

    public static final class Outcome {
        public final boolean authStopped;
        public final Long retryDelayMs;

        Outcome(boolean authStopped, Long retryDelayMs) {
            this.authStopped = authStopped;
            this.retryDelayMs = retryDelayMs;
        }
    }

    private OutboxSync() {
    }

    public static Outcome run(Store store, KioskApi api, long now, Random random) {
        synchronized (LOCK) {
            store.releaseSending();
            Long delay = null;
            while (true) {
                OutboxBatchEntity row = store.claim(now);
                if (row == null) {
                    break;
                }
                String payload = row.payloadJson;
                String key = row.idempotencyKey;
                Http http;
                try {
                    http = post(api, key, payload);
                } catch (IOException e) {
                    delay = sooner(delay, backoff(store, row, now, null, null, "offline", random));
                    continue;
                }
                if (http.code == 401) {
                    row.state = QUEUED;
                    row.lastHttp = 401;
                    row.lastError = http.message.isEmpty() ? "UNAUTHORIZED" : http.message;
                    row.responseJson = http.raw;
                    store.update(row);
                    store.markAuthRequired();
                    return new Outcome(true, null);
                }
                if (http.batch != null && (http.code == 201 || (http.code >= 200 && http.code < 300))) {
                    store.markAccepted(row, http.batch, http.raw, now);
                    store.clearAuthRequired();
                    continue;
                }
                if (http.code == 409 && http.error != null && http.error.error != null
                        && "DUPLICATE_SUBMISSION".equals(http.error.error.code)
                        && http.error.originalResult != null) {
                    String raw = http.raw == null ? "" : http.raw;
                    store.markAccepted(row, http.error.originalResult, raw, now);
                    store.clearAuthRequired();
                    continue;
                }
                if (http.code == 409 && http.error != null && http.error.error != null
                        && "PROMO_LOCKED".equals(http.error.error.code)) {
                    store.markAttention(row, 409, http.message, http.raw);
                    DayDto day = pullDay(api, payload);
                    if (day != null) {
                        store.applyLocked(row, day, now);
                    }
                    continue;
                }
                if (http.code == 400 || http.code == 403 || http.code == 404 || http.code == 422
                        || http.code == 409) {
                    store.markAttention(row, http.code, http.message, http.raw);
                    continue;
                }
                if (http.code == 429 || http.code >= 500) {
                    delay = sooner(delay, backoff(store, row, now, http.retryAfterSeconds, http.code, http.message, random));
                    continue;
                }
                store.markAttention(row, http.code, http.message, http.raw);
            }
            return new Outcome(false, delay);
        }
    }

    private static long backoff(Store store, OutboxBatchEntity row, long now, Long retryAfter,
                                Integer http, String message, Random random) {
        row.attempts = row.attempts + 1;
        long wait = Backoff.delayMillis(row.attempts, retryAfter, random);
        row.state = QUEUED;
        row.nextAttemptAt = now + wait;
        row.lastHttp = http;
        row.lastError = message == null || message.isEmpty() ? "HTTP" : message;
        store.update(row);
        return wait;
    }

    private static Long sooner(Long current, long next) {
        if (current == null || next < current) {
            return next;
        }
        return current;
    }

    private static Http post(KioskApi api, String key, String payload) throws IOException {
        RequestBody body = RequestBody.create(payload == null ? "" : payload, JSON);
        Response<BatchResponse> response = api.postBatch(key, body).execute();
        return read(response);
    }

    private static DayDto pullDay(KioskApi api, String payload) {
        String store = SyncApply.storeCode(payload);
        String date = SyncApply.businessDate(payload);
        if (store.isEmpty() || date.isEmpty()) {
            return null;
        }
        try {
            Response<DayDto> response = api.day(store, date).execute();
            if (!response.isSuccessful()) {
                return null;
            }
            return response.body();
        } catch (IOException e) {
            return null;
        }
    }

    private static Http read(Response<BatchResponse> response) throws IOException {
        Http http = new Http();
        http.code = response.code();
        String retry = response.headers().get("Retry-After");
        if (retry != null) {
            try {
                http.retryAfterSeconds = Long.parseLong(retry.trim());
            } catch (NumberFormatException ignored) {
                http.retryAfterSeconds = null;
            }
        }
        if (response.isSuccessful()) {
            http.batch = response.body();
            http.raw = http.batch == null ? "" : gson().toJson(http.batch);
            http.message = "";
            return http;
        }
        String raw = response.errorBody() == null ? "" : response.errorBody().string();
        http.raw = raw;
        try {
            http.error = raw.isEmpty() ? null : gson().fromJson(raw, ApiErrorResponse.class);
        } catch (RuntimeException e) {
            http.error = null;
        }
        http.message = SyncApply.describe(http.error);
        if (http.message.isEmpty()) {
            http.message = "HTTP " + http.code;
        }
        return http;
    }

    private static Gson gson() {
        return ApiClient.gson();
    }

    private static final class Http {
        int code;
        BatchResponse batch;
        ApiErrorResponse error;
        String raw = "";
        String message = "";
        Long retryAfterSeconds;
    }
}
