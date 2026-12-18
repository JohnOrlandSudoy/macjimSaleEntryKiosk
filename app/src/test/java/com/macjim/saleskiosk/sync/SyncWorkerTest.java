package com.macjim.saleskiosk.sync;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.macjim.saleskiosk.data.api.DsrApi;
import com.macjim.saleskiosk.data.api.dto.ValidateSalesResponse;
import com.macjim.saleskiosk.data.db.entity.OutboxBatchEntity;

import org.junit.Test;

import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;

public class SyncWorkerTest {

    @Test
    public void runReleasesSendingEvenWithNoApi() {
        AtomicBoolean released = new AtomicBoolean(false);
        OutboxSync.Store store = new OutboxSync.Store() {
            @Override
            public void releaseSending() {
                released.set(true);
            }

            @Override
            public OutboxBatchEntity claim(long now) {
                return null;
            }

            @Override
            public void update(OutboxBatchEntity row) {
            }

            @Override
            public void markAccepted(OutboxBatchEntity row, ValidateSalesResponse response,
                                     String responseJson, long now) {
            }

            @Override
            public void markSubmittedElsewhere(OutboxBatchEntity row, String message,
                                               String responseJson, long now) {
            }

            @Override
            public void markPortalLocked(OutboxBatchEntity row, String message, String responseJson, long now) {
            }

            @Override
            public void markValidationRejected(OutboxBatchEntity row, String message, String responseJson, long now) {
            }

            @Override
            public void markAttention(OutboxBatchEntity row, int http, String error, String responseJson) {
            }

            @Override
            public void markAuthRequired() {
            }

            @Override
            public void clearAuthRequired() {
            }
        };
        OutboxSync.Outcome outcome = OutboxSync.run(store, (DsrApi) null, 1L, new Random(1));
        assertFalse(outcome.authStopped);
        assertNull(outcome.retryDelayMs);
        assertTrue(released.get());
    }
}