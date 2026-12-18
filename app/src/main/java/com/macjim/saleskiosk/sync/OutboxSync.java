package com.macjim.saleskiosk.sync;

import com.macjim.saleskiosk.data.api.DsrApi;
import com.macjim.saleskiosk.data.db.entity.OutboxBatchEntity;

import java.util.Random;

/**
 * Outbox push loop. Step A4 will POST Joy validate-sales.
 * Until then rows stay QUEUED and are not sent on the removed sales-batches API.
 */
public final class OutboxSync {

    public static final String QUEUED = "QUEUED";
    public static final String SENDING = "SENDING";
    public static final String ACCEPTED = "ACCEPTED";
    public static final String NEEDS_ATTENTION = "NEEDS_ATTENTION";
    public static final String DIFFERS = "Server total differs";

    private static final Object LOCK = new Object();

    public interface Store {
        void releaseSending();

        OutboxBatchEntity claim(long now);

        void update(OutboxBatchEntity row);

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
            // A4 wires validate-sales. Keep rows queued so a later sync can send them.
            return new Outcome(false, null);
        }
    }
}
