package com.macjim.saleskiosk.kiosk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class IdleControllerTest {

    @Test
    public void dimsAt60SecondsAndLocksAt300() {
        Harness harness = new Harness();
        harness.idle.start(false);
        harness.clock.advance(59_000);
        assertFalse(harness.dimmed);
        assertEquals(0, harness.locks);
        harness.clock.advance(1_000);
        assertTrue(harness.dimmed);
        harness.clock.advance(240_000);
        assertEquals(1, harness.locks);
    }

    @Test
    public void touchRestoresBrightnessAndRestartsTheTimers() {
        Harness harness = new Harness();
        harness.idle.start(false);
        harness.clock.advance(60_000);
        assertTrue(harness.dimmed);
        harness.idle.noteInteraction();
        assertFalse(harness.dimmed);
        harness.clock.advance(60_000);
        assertTrue(harness.dimmed);
        assertEquals(0, harness.locks);
        harness.clock.advance(240_000);
        assertEquals(1, harness.locks);
    }

    @Test
    public void scanCountsAsInteraction() {
        Harness harness = new Harness();
        harness.idle.start(false);
        harness.clock.advance(50_000);
        harness.idle.noteScan();
        harness.clock.advance(50_000);
        assertFalse(harness.dimmed);
        assertEquals(0, harness.locks);
    }

    @Test
    public void customDurationsReplaceTheDefaults() {
        Harness harness = new Harness();
        harness.idle.setDurations(10, 20);
        harness.idle.start(false);
        harness.clock.advance(10_000);
        assertTrue(harness.dimmed);
        harness.clock.advance(10_000);
        assertEquals(1, harness.locks);
    }

    @Test
    public void chargingKeepsTheScreenOn() {
        Harness harness = new Harness();
        harness.idle.start(true);
        assertTrue(harness.keepScreenOn);
        harness.idle.setCharging(false);
        assertFalse(harness.keepScreenOn);
        harness.idle.setCharging(true);
        assertTrue(harness.keepScreenOn);
    }

    @Test
    public void secondsFallBackWhenMissing() {
        assertEquals(60, IdleController.seconds(null, 60));
        assertEquals(60, IdleController.seconds("  ", 60));
        assertEquals(60, IdleController.seconds("-1", 60));
        assertEquals(60, IdleController.seconds("nope", 60));
        assertEquals(90, IdleController.seconds("90", 60));
    }

    private static final class Harness implements IdleController.Callbacks {
        private final ManualClock clock = new ManualClock();
        private final IdleController idle = new IdleController(this, clock);
        private boolean dimmed;
        private boolean keepScreenOn;
        private int locks;

        @Override
        public void setKeepScreenOn(boolean on) {
            keepScreenOn = on;
        }

        @Override
        public void setDimmed(boolean dimmed) {
            this.dimmed = dimmed;
        }

        @Override
        public void onIdleLock() {
            locks++;
        }
    }

    private static final class ManualClock implements IdleController.Scheduler {
        private final List<Pending> pending = new ArrayList<>();
        private long now;

        @Override
        public void postDelayed(Runnable task, long delayMs) {
            pending.add(new Pending(now + delayMs, task));
        }

        @Override
        public void cancel(Runnable task) {
            Iterator<Pending> it = pending.iterator();
            while (it.hasNext()) {
                if (it.next().task == task) {
                    it.remove();
                }
            }
        }

        void advance(long ms) {
            long target = now + ms;
            while (true) {
                Pending next = null;
                for (Pending item : pending) {
                    if (item.at <= target && (next == null || item.at < next.at)) {
                        next = item;
                    }
                }
                if (next == null) {
                    now = target;
                    return;
                }
                pending.remove(next);
                now = next.at;
                next.task.run();
            }
        }
    }

    private static final class Pending {
        private final long at;
        private final Runnable task;

        private Pending(long at, Runnable task) {
            this.at = at;
            this.task = task;
        }
    }
}
