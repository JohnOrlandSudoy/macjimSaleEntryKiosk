package com.macjim.saleskiosk.sync;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.macjim.saleskiosk.data.api.ApiClient;
import com.macjim.saleskiosk.data.api.DsrApi;
import com.macjim.saleskiosk.data.api.dto.ValidateSalesResponse;
import com.macjim.saleskiosk.data.db.entity.OutboxBatchEntity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public class OutboxSyncTest {

    private MockWebServer server;
    private MemoryStore store;

    @Before
    public void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        store = new MemoryStore();
    }

    @After
    public void tearDown() throws Exception {
        server.shutdown();
    }

    @Test
    public void accepted201MarksRowAccepted() throws Exception {
        server.enqueue(success201());
        store.rows.add(queued());
        OutboxSync.run(store, api(), 1L, new Random(1));
        assertEquals(OutboxSync.ACCEPTED, store.rows.get(0).state);
        assertTrue(store.accepted.get() > 0);
    }

    @Test
    public void alreadyExistsMarksSubmittedElsewhere() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(409)
                .setBody("{\"statusCode\":409,\"message\":\"Sales already exist for this date\"}"));
        store.rows.add(queued());
        OutboxSync.run(store, api(), 1L, new Random(1));
        assertTrue(store.elsewhere.get() > 0);
        assertEquals(OutboxSync.ACCEPTED, store.rows.get(0).state);
    }

    @Test
    public void invalidBarcodeRejectedNeedsAttention() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(400)
                .setBody("{\"statusCode\":400,\"message\":\"Invalid barcode 000\"}"));
        store.rows.add(queued());
        OutboxSync.run(store, api(), 1L, new Random(1));
        assertTrue(store.rejected.get() > 0);
        assertEquals(OutboxSync.NEEDS_ATTENTION, store.rows.get(0).state);
    }

    @Test
    public void serverErrorRetriesSameKey() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(500).setBody("{\"message\":\"fail\"}"));
        OutboxBatchEntity row = queued();
        row.idempotencyKey = "same-key";
        store.rows.add(row);
        OutboxSync.Outcome outcome = OutboxSync.run(store, api(), 1_000L, new Random(1));
        assertEquals(OutboxSync.QUEUED, store.rows.get(0).state);
        assertEquals("same-key", store.rows.get(0).idempotencyKey);
        assertTrue(store.rows.get(0).nextAttemptAt > 1_000L);
        assertFalse(outcome.authStopped);
    }

  private DsrApi api() {
        OkHttpClient client = new OkHttpClient();
        return new Retrofit.Builder()
                .baseUrl(server.url("/"))
                .client(client)
                .addConverterFactory(GsonConverterFactory.create(ApiClient.gson()))
                .build()
                .create(DsrApi.class);
    }

    private static MockResponse success201() {
        return new MockResponse().setResponseCode(201).setBody(
                "{\"store_code\":\"SNE\",\"status\":\"for_matching\","
                        + "\"portal_gross_amount\":1999.00,\"portal_qty\":1}");
    }

    private static OutboxBatchEntity queued() {
        OutboxBatchEntity row = new OutboxBatchEntity();
        row.idempotencyKey = "key-1";
        row.businessDate = "2026-11-29";
        row.promoCodes = "188660";
        row.payloadJson = "{\"sales_date\":\"2026-11-29\",\"store_code\":\"SNE\","
                + "\"items\":[{\"promo_code\":\"188660\",\"barcode_no\":\"1\","
                + "\"manual_price\":10.00,\"qty\":1,\"disc_pct\":0}]}";
        row.state = OutboxSync.QUEUED;
        row.nextAttemptAt = 0;
        row.attempts = 0;
        return row;
    }

    private static final class MemoryStore implements OutboxSync.Store {
        final List<OutboxBatchEntity> rows = new ArrayList<>();
        final AtomicInteger accepted = new AtomicInteger();
        final AtomicInteger elsewhere = new AtomicInteger();
        final AtomicInteger rejected = new AtomicInteger();

        @Override
        public void releaseSending() {
        }

        @Override
        public OutboxBatchEntity claim(long now) {
            for (OutboxBatchEntity row : rows) {
                if (OutboxSync.QUEUED.equals(row.state) && row.nextAttemptAt <= now) {
                    row.state = OutboxSync.SENDING;
                    return row;
                }
            }
            return null;
        }

        @Override
        public void update(OutboxBatchEntity row) {
        }

        @Override
        public void markAccepted(OutboxBatchEntity row, ValidateSalesResponse response,
                                String responseJson, long now) {
            accepted.incrementAndGet();
            row.state = OutboxSync.ACCEPTED;
        }

        @Override
        public void markSubmittedElsewhere(OutboxBatchEntity row, String message,
                                           String responseJson, long now) {
            elsewhere.incrementAndGet();
            row.state = OutboxSync.ACCEPTED;
        }

        @Override
        public void markPortalLocked(OutboxBatchEntity row, String message, String responseJson, long now) {
            row.state = OutboxSync.ACCEPTED;
        }

        @Override
        public void markValidationRejected(OutboxBatchEntity row, String message, String responseJson, long now) {
            rejected.incrementAndGet();
            row.state = OutboxSync.NEEDS_ATTENTION;
        }

        @Override
        public void markAttention(OutboxBatchEntity row, int http, String error, String responseJson) {
            row.state = OutboxSync.NEEDS_ATTENTION;
        }

        @Override
        public void markAuthRequired() {
        }

        @Override
        public void clearAuthRequired() {
        }
    }
}