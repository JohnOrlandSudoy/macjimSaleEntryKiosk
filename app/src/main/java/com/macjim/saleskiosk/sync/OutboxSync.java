package com.macjim.saleskiosk.sync;

import com.google.gson.Gson;
import com.macjim.saleskiosk.data.api.ApiClient;
import com.macjim.saleskiosk.data.api.DsrApi;
import com.macjim.saleskiosk.data.api.dto.ValidateSalesResponse;
import com.macjim.saleskiosk.data.db.entity.OutboxBatchEntity;

import java.io.IOException;
import java.util.Random;

import okhttp3.MediaType;
import okhttp3.RequestBody;
import retrofit2.Response;

/**
 * Posts each due outbox row with Joy validate-sales. Retries keep the same key and stored JSON.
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

        void markAccepted(OutboxBatchEntity row, ValidateSalesResponse response, String responseJson, long now);

        void markSubmittedElsewhere(OutboxBatchEntity row, String message, String responseJson, long now);

        void markPortalLocked(OutboxBatchEntity row, String message, String responseJson, long now);

        void markValidationRejected(OutboxBatchEntity row, String message, String responseJson, long now);

        void markAttention(OutboxBatchEntity row, int http, String error, String responseJson);

        void markAuthRequired();

        void clearAuthRequired();
    }

    public static final class Outcome {
        public final boolean authStopped;
        public final Long retryDelayMs;

        public Outcome(boolean authStopped, Long retryDelayMs) {
            this.authStopped = authStopped;
            this.retryDelayMs = retryDelayMs;
        }
    }

    private OutboxSync() {
    }

    public static Outcome run(Store store, DsrApi api, long now, Random random) {
        synchronized (LOCK) {
            store.releaseSending();
            if (api == null) {
                return new Outcome(false, null);
            }
            Long delay = null;
            while (true) {
                OutboxBatchEntity row = store.claim(now);
                if (row == null) {
                    break;
                }
                String payload = row.payloadJson == null ? "" : row.payloadJson;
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
                SyncApply.HttpKind kind = SyncApply.classify(http.code, http.message);
                if (kind == SyncApply.HttpKind.ACCEPTED && http.body != null) {
                    store.markAccepted(row, http.body, http.raw, now);
                    store.clearAuthRequired();
                    continue;
                }
                if (kind == SyncApply.HttpKind.SUBMITTED_ELSEWHERE) {
                    store.markSubmittedElsewhere(row, http.message, http.raw, now);
                    store.clearAuthRequired();
                    continue;
                }
                if (kind == SyncApply.HttpKind.PORTAL_LOCKED) {
                    String banner = SyncApply.portalLockedBanner(http.message);
                    store.markPortalLocked(row, banner, http.raw, now);
                    store.clearAuthRequired();
                    continue;
                }
                if (kind == SyncApply.HttpKind.VALIDATION_REJECTED) {
                    store.markValidationRejected(row, http.message, http.raw, now);
                    store.clearAuthRequired();
                    continue;
                }
                if (kind == SyncApply.HttpKind.RETRY) {
                    delay = sooner(delay, backoff(store, row, now, http.retryAfterSeconds, http.code, http.message, random));
                    continue;
                }
                if (http.code == 400 || http.code == 403 || http.code == 404 || http.code == 409) {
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

    private static Http post(DsrApi api, String key, String payload) throws IOException {
        RequestBody body = RequestBody.create(payload, JSON);
        Response<ValidateSalesResponse> response = api.validateSales(key, body).execute();
        return read(response);
    }

    private static Http read(Response<ValidateSalesResponse> response) throws IOException {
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
            http.body = response.body();
            http.raw = http.body == null ? "" : gson().toJson(http.body);
            http.message = "";
            return http;
        }
        String raw = response.errorBody() == null ? "" : response.errorBody().string();
        http.raw = raw;
        http.message = SyncApply.joyMessage(raw);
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
        ValidateSalesResponse body;
        String raw = "";
        String message = "";
        Long retryAfterSeconds;
    }
}