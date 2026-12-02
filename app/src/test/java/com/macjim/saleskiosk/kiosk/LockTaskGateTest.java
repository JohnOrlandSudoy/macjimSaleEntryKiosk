package com.macjim.saleskiosk.kiosk;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LockTaskGateTest {

    @Test
    public void startsOnlyWhenFreeAndUnlocked() {
        assertTrue(LockTaskGate.shouldStart(false, false, false));
        assertFalse(LockTaskGate.shouldStart(true, false, false));
        assertFalse(LockTaskGate.shouldStart(false, true, false));
        assertFalse(LockTaskGate.shouldStart(false, false, true));
    }

    @Test
    public void fullLockNeedsOwnerAndPermission() {
        assertTrue(LockTaskGate.fullLock(true, true));
        assertFalse(LockTaskGate.fullLock(false, true));
        assertFalse(LockTaskGate.fullLock(true, false));
        assertFalse(LockTaskGate.fullLock(false, false));
    }
}
