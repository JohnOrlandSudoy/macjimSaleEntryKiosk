package com.macjim.saleskiosk.kiosk;

import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

import java.lang.ref.WeakReference;

/**
 * Dims the screen after idle, then returns to the system PIN.
 * Does not start lock task. Scans count as interaction once the scanner exists.
 */
public final class IdleController {

    public static final int DEFAULT_DIM_SEC = 60;
    public static final int DEFAULT_LOCK_SEC = 300;
    public static final float DIM_BRIGHTNESS = 0.05f;

    public interface Callbacks {
        void setKeepScreenOn(boolean on);

        void setDimmed(boolean dimmed);

        void onIdleLock();
    }

    public interface Scheduler {
        void postDelayed(Runnable task, long delayMs);

        void cancel(Runnable task);
    }

    public static final class HandlerScheduler implements Scheduler {
        private final Handler handler;

        public HandlerScheduler(Handler handler) {
            this.handler = handler;
        }

        @Override
        public void postDelayed(Runnable task, long delayMs) {
            handler.postDelayed(task, delayMs);
        }

        @Override
        public void cancel(Runnable task) {
            handler.removeCallbacks(task);
        }
    }

    private static WeakReference<IdleController> active = new WeakReference<>(null);

    private final Callbacks callbacks;
    private final Scheduler scheduler;
    private final Runnable dimTask;
    private final Runnable lockTask;

    private long dimAfterMs = DEFAULT_DIM_SEC * 1000L;
    private long lockAfterMs = DEFAULT_LOCK_SEC * 1000L;
    private boolean started;
    private boolean dimmed;

    public IdleController(Callbacks callbacks, Scheduler scheduler) {
        this.callbacks = callbacks;
        this.scheduler = scheduler;
        this.dimTask = () -> {
            dimmed = true;
            callbacks.setDimmed(true);
        };
        this.lockTask = callbacks::onIdleLock;
    }

    public static IdleController onMain(Callbacks callbacks) {
        return new IdleController(callbacks, new HandlerScheduler(new Handler(Looper.getMainLooper())));
    }

    public void start(boolean charging) {
        started = true;
        active = new WeakReference<>(this);
        setCharging(charging);
        arm();
    }

    public void stop() {
        started = false;
        scheduler.cancel(dimTask);
        scheduler.cancel(lockTask);
        if (dimmed) {
            dimmed = false;
            callbacks.setDimmed(false);
        }
        if (active.get() == this) {
            active = new WeakReference<>(null);
        }
    }

    public void noteInteraction() {
        if (!started) {
            return;
        }
        if (dimmed) {
            dimmed = false;
            callbacks.setDimmed(false);
        }
        arm();
    }

    /** Scanner input is an interaction. ScanRouter will call this in a later step. */
    public void noteScan() {
        noteInteraction();
    }

    public void setDurations(int dimAfterSec, int lockAfterSec) {
        long dim = Math.max(0, dimAfterSec) * 1000L;
        long lock = Math.max(0, lockAfterSec) * 1000L;
        if (dim == dimAfterMs && lock == lockAfterMs) {
            return;
        }
        dimAfterMs = dim;
        lockAfterMs = lock;
        if (started) {
            arm();
        }
    }

    public void setCharging(boolean charging) {
        callbacks.setKeepScreenOn(charging);
    }

    static void deliverPower(Intent intent) {
        IdleController current = active.get();
        if (current == null || intent == null || intent.getAction() == null) {
            return;
        }
        if (Intent.ACTION_POWER_CONNECTED.equals(intent.getAction())) {
            current.setCharging(true);
        } else if (Intent.ACTION_POWER_DISCONNECTED.equals(intent.getAction())) {
            current.setCharging(false);
        }
    }

    public static int seconds(String raw, int fallback) {
        if (raw == null || raw.trim().isEmpty()) {
            return fallback;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            return value < 0 ? fallback : value;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private void arm() {
        scheduler.cancel(dimTask);
        scheduler.cancel(lockTask);
        scheduler.postDelayed(dimTask, dimAfterMs);
        scheduler.postDelayed(lockTask, lockAfterMs);
    }
}
