package com.macjim.saleskiosk.sync;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

import com.macjim.saleskiosk.data.api.DsrApi;
import com.macjim.saleskiosk.data.db.entity.OutboxBatchEntity;

import org.junit.Test;

import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Until Step A4, OutboxSync does not POST. It only releases stuck SENDING rows.
 */
public class SyncWorkerTest {

    @Test
    public void runIsNoOpUntilValidateSalesIsWired() {
        AtomicBoolean released = new AtomicBoolean(false);
        OutboxSync.Store store = new OutboxSync.Store() {
            @Override
            public void releaseSending() {
                released.set(true);
            }

            @Override
            public OutboxBatchEntity claim(long now) {
                throw new AssertionError("must not claim until A4");
            }

            @Override
            public void update(OutboxBatchEntity row) {
                throw new AssertionError("must not update until A4");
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
        org.junit.Assert.assertTrue(released.get());
    }
}
