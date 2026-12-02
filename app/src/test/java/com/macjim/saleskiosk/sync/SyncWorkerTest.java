package com.macjim.saleskiosk.sync;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.macjim.saleskiosk.data.api.ApiClient;
import com.macjim.saleskiosk.data.api.KioskApi;
import com.macjim.saleskiosk.data.api.dto.BatchResponse;
import com.macjim.saleskiosk.data.api.dto.DayDto;
import com.macjim.saleskiosk.data.db.entity.OutboxBatchEntity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeUnit;

import androidx.work.Constraints;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * The worker's POST loop. Room is not required: {@link OutboxSync#run} is what {@link SyncWorker} calls.
 */
public class SyncWorkerTest {

    private static final String PAYLOAD = "{\"idempotency_key\":\"key-1\",\"store_code\":\"SJDM\","
            + "\"business_date\":\"2026-11-25\",\"promos\":["
            + "{\"promo_code\":\"P-014\",\"net_total\":\"10.00\"},"
            + "{\"promo_code\":\"P-030\",\"net_total\":\"0.00\"}]}";

    private static final String CREATED = "{\"batch_id\":\"bat_1\",\"revision\":1,\"status\":\"SENT\","
            + "\"promos\":[{\"promo_code\":\"P-014\",\"status\":\"SENT\",\"locked\":true,"
            + "\"server_net_total\":\"10.00\",\"server_qty\":1},"
            + "{\"promo_code\":\"P-030\",\"status\":\"SENT\",\"locked\":true,"
            + "\"server_net_total\":\"0.00\",\"server_qty\":0}]}";

    private MockWebServer server;
    private KioskApi api;

    @Before
    public void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        api = new Retrofit.Builder()
                .baseUrl(server.url("/"))
                .client(new OkHttpClient())
                .addConverterFactory(GsonConverterFactory.create(ApiClient.gson()))
                .build()
                .create(KioskApi.class);
    }

    @After
    public void tearDown() throws Exception {
        server.shutdown();
    }

    @Test
    public void created201MarksTheBatchAccepted() throws Exception {
        server.enqueue(json(201, CREATED));
        MemoryStore store = new MemoryStore();
        OutboxBatchEntity row = queued("key-1", "P-014,P-030");
        store.rows.add(row);
        OutboxSync.Outcome outcome = OutboxSync.run(store, api, 1_000L, new Random(1));
        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
        assertEquals(PAYLOAD, request.getBody().readUtf8());
        assertEquals("key-1", request.getHeader("Idempotency-Key"));
        assertEquals("/sales-batches", request.getPath());
        assertFalse(outcome.authStopped);
        assertNull(outcome.retryDelayMs);
        assertEquals(OutboxSync.ACCEPTED, row.state);
        assertEquals("bat_1", row.batchId);
        assertTrue(store.authCleared);
        assertFalse(store.authRequired);
    }

    @Test
    public void duplicate409UsesTheOriginalResult() throws Exception {
        String body = "{\"error\":{\"code\":\"DUPLICATE_SUBMISSION\",\"message\":\"Already processed\","
                + "\"request_id\":\"req_d\"},\"original_result\":{\"batch_id\":\"bat_dup\",\"revision\":1,"
                + "\"status\":\"SENT\",\"promos\":[{\"promo_code\":\"P-014\",\"status\":\"SENT\","
                + "\"locked\":true,\"server_net_total\":\"10.00\",\"server_qty\":1}]}}";
        server.enqueue(json(409, body));
        MemoryStore store = new MemoryStore();
        OutboxBatchEntity row = queued("key-1", "P-014");
        store.rows.add(row);
        OutboxSync.run(store, api, 1_000L, new Random(1));
        assertEquals(OutboxSync.ACCEPTED, row.state);
        assertEquals("bat_dup", row.batchId);
        assertEquals(PAYLOAD, server.takeRequest(1, TimeUnit.SECONDS).getBody().readUtf8());
    }

    @Test
    public void locked409NeedsAttentionAndReadsTheDay() throws Exception {
        server.enqueue(json(409, "{\"error\":{\"code\":\"PROMO_LOCKED\",\"message\":\"Locked\","
                + "\"request_id\":\"req_l\"}}"));
        server.enqueue(json(200, "{\"business_date\":\"2026-11-25\",\"batch_id\":\"bat_locked\","
                + "\"promos\":[{\"promo_code\":\"P-014\",\"status\":\"SENT\",\"locked\":true},"
                + "{\"promo_code\":\"P-030\",\"status\":\"OPEN\",\"locked\":false}]}"));
        MemoryStore store = new MemoryStore();
        OutboxBatchEntity row = queued("key-1", "P-014,P-030");
        store.rows.add(row);
        OutboxSync.run(store, api, 1_000L, new Random(1));
        assertEquals(OutboxSync.NEEDS_ATTENTION, row.state);
        assertEquals(Integer.valueOf(409), row.lastHttp);
        assertTrue(row.lastError.contains("PROMO_LOCKED"));
        List<SyncApply.Lock> locks = SyncApply.locks(row.promoCodes, store.lockedDay);
        assertTrue(locks.get(0).serverLocked);
        assertEquals("P-014", locks.get(0).promoCode);
        assertFalse(locks.get(1).serverLocked);
        assertEquals(2, server.getRequestCount());
    }

    @Test
    public void validation422StaysForFixAndIsNotRetried() throws Exception {
        String body = "{\"error\":{\"code\":\"VALIDATION_FAILED\",\"message\":\"Recon does not match\","
                + "\"request_id\":\"req_1\",\"details\":[{\"field\":\"promos[0].recon.card\","
                + "\"code\":\"RECON_MISMATCH\",\"message\":\"Cash + card must equal total\"}]}}";
        server.enqueue(json(422, body));
        MemoryStore store = new MemoryStore();
        OutboxBatchEntity row = queued("key-1", "P-014,P-030");
        store.rows.add(row);
        OutboxSync.run(store, api, 1_000L, new Random(1));
        OutboxSync.run(store, api, 9_000_000L, new Random(1));
        assertEquals(OutboxSync.NEEDS_ATTENTION, row.state);
        assertEquals(0, row.attempts);
        assertTrue(row.lastError.contains("RECON_MISMATCH"));
        assertTrue(row.responseJson.contains("promos[0].recon.card"));
        assertEquals(1, server.getRequestCount());
        OutboxFix.Plan plan = OutboxFix.plan(PAYLOAD, row.responseJson);
        assertTrue(plan.recon.contains("P-014"));
        assertTrue(plan.recon.contains("P-030"));
        assertTrue(plan.open.isEmpty());
    }

    @Test
    public void server500RetriesTheSameKeyAndBody() throws Exception {
        server.enqueue(json(500, "{\"error\":{\"code\":\"SERVER\",\"message\":\"no\"}}"));
        server.enqueue(json(201, CREATED));
        MemoryStore store = new MemoryStore();
        OutboxBatchEntity row = queued("key-1", "P-014,P-030");
        store.rows.add(row);
        OutboxSync.Outcome first = OutboxSync.run(store, api, 5_000L, new Random(3));
        RecordedRequest failed = server.takeRequest(1, TimeUnit.SECONDS);
        assertEquals(PAYLOAD, failed.getBody().readUtf8());
        assertEquals("key-1", failed.getHeader("Idempotency-Key"));
        assertEquals(OutboxSync.QUEUED, row.state);
        assertEquals(1, row.attempts);
        assertEquals(Integer.valueOf(500), row.lastHttp);
        assertEquals(PAYLOAD, row.payloadJson);
        assertTrue(first.retryDelayMs >= 24_000L && first.retryDelayMs <= 36_000L);
        assertEquals(5_000L + first.retryDelayMs, row.nextAttemptAt);
        OutboxSync.Outcome second = OutboxSync.run(store, api, row.nextAttemptAt, new Random(3));
        RecordedRequest again = server.takeRequest(1, TimeUnit.SECONDS);
        assertEquals(PAYLOAD, again.getBody().readUtf8());
        assertEquals("key-1", again.getHeader("Idempotency-Key"));
        assertEquals(OutboxSync.ACCEPTED, row.state);
        assertNull(second.retryDelayMs);
        assertEquals(1, row.attempts);
    }

    @Test
    public void retryAfterIsHonoured() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(429)
                .addHeader("Retry-After", "90")
                .addHeader("Content-Type", "application/json")
                .setBody("{\"error\":{\"code\":\"RATE_LIMIT\",\"message\":\"slow\"}}"));
        MemoryStore store = new MemoryStore();
        OutboxBatchEntity row = queued("key-1", "P-014");
        store.rows.add(row);
        OutboxSync.Outcome outcome = OutboxSync.run(store, api, 1_000L, new Random(1));
        assertEquals(Long.valueOf(90_000L), outcome.retryDelayMs);
        assertEquals(91_000L, row.nextAttemptAt);
        assertEquals(PAYLOAD, row.payloadJson);
    }

    @Test
    public void unauthorized401StopsTheQueue() throws Exception {
        server.enqueue(json(401, "{\"error\":{\"code\":\"UNAUTHORIZED\",\"message\":\"Device not authorised\"}}"));
        MemoryStore store = new MemoryStore();
        OutboxBatchEntity first = queued("key-1", "P-014");
        first.createdAt = 1;
        OutboxBatchEntity second = queued("key-2", "P-030");
        second.createdAt = 2;
        store.rows.add(first);
        store.rows.add(second);
        OutboxSync.Outcome outcome = OutboxSync.run(store, api, 1_000L, new Random(1));
        assertTrue(outcome.authStopped);
        assertTrue(store.authRequired);
        assertEquals(1, server.getRequestCount());
        assertEquals(OutboxSync.QUEUED, first.state);
        assertEquals(0, first.attempts);
        assertEquals(OutboxSync.QUEUED, second.state);
        assertEquals("key-1", server.takeRequest(1, TimeUnit.SECONDS).getHeader("Idempotency-Key"));
    }

    @Test
    public void backoffCapsAtOneHour() {
        assertEquals(30_000L, Backoff.delayMillis(1, null, null));
        assertEquals(60_000L, Backoff.delayMillis(2, null, null));
        assertEquals(Backoff.CAP_MS, Backoff.delayMillis(8, null, null));
        assertEquals(90_000L, Backoff.delayMillis(4, 90L, null));
        for (int i = 0; i < 40; i++) {
            long wait = Backoff.delayMillis(1, null, new Random(i));
            assertTrue(wait >= 24_000L && wait <= 36_000L);
        }
    }

    @Test
    public void aDifferentServerTotalIsFlaggedAndALineErrorOpensThatPromo() {
        BatchResponse response = ApiClient.gson().fromJson(CREATED, BatchResponse.class);
        response.promos.get(0).serverNetTotal = "9.00";
        List<SyncApply.Sent> sent = SyncApply.sent(PAYLOAD, "P-014,P-030", response);
        assertTrue(sent.get(0).differs);
        assertFalse(sent.get(1).differs);
        String error = "{\"error\":{\"code\":\"VALIDATION_FAILED\",\"message\":\"line\","
                + "\"details\":[{\"field\":\"promos[1].lines[0].line_total\","
                + "\"code\":\"LINE_TOTAL_MISMATCH\",\"message\":\"no\"}]}}";
        OutboxFix.Plan plan = OutboxFix.plan(PAYLOAD, error);
        assertEquals("P-030", plan.open.get(0));
        assertTrue(plan.recon.contains("P-014"));
        assertFalse(plan.open.contains("P-014"));
    }

    @Test
    public void retryWorkWaitsOnAConnectedNetwork() {
        OneTimeWorkRequest work = new OneTimeWorkRequest.Builder(SyncWorker.class)
                .setInitialDelay(30_000L, TimeUnit.MILLISECONDS)
                .setConstraints(new Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build())
                .build();
        assertEquals(30_000L, work.getWorkSpec().initialDelay);
        assertEquals(NetworkType.CONNECTED, work.getWorkSpec().constraints.getRequiredNetworkType());
    }

    private static MockResponse json(int code, String body) {
        return new MockResponse()
                .setResponseCode(code)
                .addHeader("Content-Type", "application/json")
                .setBody(body);
    }

    private static OutboxBatchEntity queued(String key, String codes) {
        OutboxBatchEntity row = new OutboxBatchEntity();
        row.idempotencyKey = key;
        row.businessDate = "2026-11-25";
        row.promoCodes = codes;
        row.payloadJson = PAYLOAD;
        row.bodySha256 = "abc";
        row.state = OutboxSync.QUEUED;
        row.nextAttemptAt = 0;
        row.createdAt = key.hashCode();
        return row;
    }

    private static final class MemoryStore implements OutboxSync.Store {
        final List<OutboxBatchEntity> rows = new ArrayList<>();
        boolean authRequired;
        boolean authCleared;
        DayDto lockedDay;

        @Override
        public void releaseSending() {
            for (OutboxBatchEntity row : rows) {
                if (OutboxSync.SENDING.equals(row.state)) {
                    row.state = OutboxSync.QUEUED;
                }
            }
        }

        @Override
        public OutboxBatchEntity claim(long now) {
            OutboxBatchEntity due = null;
            for (OutboxBatchEntity row : rows) {
                if (!OutboxSync.QUEUED.equals(row.state) || row.nextAttemptAt > now) {
                    continue;
                }
                if (due == null || row.createdAt < due.createdAt) {
                    due = row;
                }
            }
            if (due != null) {
                due.state = OutboxSync.SENDING;
            }
            return due;
        }

        @Override
        public void update(OutboxBatchEntity row) {
        }

        @Override
        public void markAccepted(OutboxBatchEntity row, BatchResponse response, String responseJson, long now) {
            row.state = OutboxSync.ACCEPTED;
            row.batchId = response == null ? null : response.batchId;
            row.responseJson = responseJson;
            row.acceptedAt = now;
            boolean differs = false;
            for (SyncApply.Sent sent : SyncApply.sent(row.payloadJson, row.promoCodes, response)) {
                if (sent.differs) {
                    differs = true;
                }
            }
            row.lastError = differs ? OutboxSync.DIFFERS : null;
        }

        @Override
        public void markAttention(OutboxBatchEntity row, int http, String error, String responseJson) {
            row.state = OutboxSync.NEEDS_ATTENTION;
            row.lastHttp = http;
            row.lastError = error;
            row.responseJson = responseJson;
        }

        @Override
        public void applyLocked(OutboxBatchEntity row, DayDto day, long now) {
            lockedDay = day;
        }

        @Override
        public void markAuthRequired() {
            authRequired = true;
        }

        @Override
        public void clearAuthRequired() {
            authCleared = true;
            authRequired = false;
        }
    }
}
