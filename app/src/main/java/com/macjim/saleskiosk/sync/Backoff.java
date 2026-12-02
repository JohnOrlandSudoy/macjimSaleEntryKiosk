package com.macjim.saleskiosk.sync;

import java.util.Random;

/** Retry wait: 30s, 60s, 120s… capped at 60 minutes, then ±20%. A Retry-After header wins. */
public final class Backoff {

    public static final long BASE_MS = 30_000L;
    public static final long CAP_MS = 60L * 60L * 1000L;

    private Backoff() {
    }

    public static long delayMillis(int attempts, Long retryAfterSeconds, Random random) {
        if (retryAfterSeconds != null && retryAfterSeconds > 0) {
            return retryAfterSeconds * 1000L;
        }
        long base = BASE_MS;
        for (int i = 1; i < attempts; i++) {
            if (base >= CAP_MS / 2) {
                base = CAP_MS;
                break;
            }
            base *= 2;
        }
        if (base > CAP_MS) {
            base = CAP_MS;
        }
        if (random == null) {
            return base;
        }
        int swing = random.nextInt(401) - 200;
        long jittered = base + (base * swing) / 1000L;
        return Math.max(1000L, jittered);
    }
}
