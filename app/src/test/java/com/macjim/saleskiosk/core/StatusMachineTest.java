package com.macjim.saleskiosk.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class StatusMachineTest {

    private static final long NOW = 1_700_000_000_000L;

    @Test
    public void closeNeedsOneLine() {
        StatusMachine.Day day = open(1, 500L);
        assertNull(StatusMachine.close(day, true, NOW, 500L));
        assertEquals(StatusMachine.CLOSED, day.status);
        assertTrue(day.closed);
        assertEquals(Long.valueOf(NOW), day.closedAt);
        assertEquals(Long.valueOf(500L), day.manualTotalCents);

        StatusMachine.Day empty = open(0, 0L);
        assertEquals(StatusMachine.ERR_LINES, StatusMachine.close(empty, true, NOW));
        assertEquals(StatusMachine.OPEN, empty.status);
    }

    @Test
    public void closeRejectsManualTotalOffByOneCentavo() {
        StatusMachine.Day day = open(1, 100L);
        assertEquals(StatusMachine.ERR_BALANCE, StatusMachine.close(day, true, NOW, 99L));
        assertEquals(StatusMachine.OPEN, day.status);
        assertNull(StatusMachine.close(day, true, NOW, 100L));
        assertEquals(StatusMachine.CLOSED, day.status);
    }

    @Test
    public void closeIsForbiddenOnceItHasLeftOpen() {
        assertEquals(StatusMachine.ERR_STATUS, StatusMachine.close(closed(1), true, NOW));
        assertEquals(StatusMachine.ERR_STATUS, StatusMachine.close(awaiting(1, true), true, NOW));
        assertEquals(StatusMachine.ERR_LOCKED, StatusMachine.close(pending(1), true, NOW));
        assertEquals(StatusMachine.ERR_LOCKED, StatusMachine.close(sent(), true, NOW));
        assertEquals(StatusMachine.ERR_DATE, StatusMachine.close(open(1, 500L), false, NOW));
    }

    @Test
    public void dayOffRequiresNoLinesAndIsBalanced() {
        StatusMachine.Day day = open(0, 0L);
        assertNull(StatusMachine.dayOff(day, true, NOW));
        assertEquals(StatusMachine.AWAIT_RECON, day.status);
        assertTrue(day.closed);
        assertTrue(day.dayOff);
        assertEquals(Long.valueOf(0L), day.reconCashCents);
        assertEquals(Long.valueOf(0L), day.reconCardCents);
        assertEquals(Long.valueOf(0L), day.manualTotalCents);
        assertTrue(StatusMachine.balanced(day));

        StatusMachine.Day withLines = open(2, 800L);
        assertEquals(StatusMachine.ERR_LINES, StatusMachine.dayOff(withLines, true, NOW));
        assertEquals(StatusMachine.ERR_STATUS, StatusMachine.dayOff(closed(0), true, NOW));
        assertEquals(StatusMachine.ERR_DATE, StatusMachine.dayOff(open(0, 0L), false, NOW));
        assertEquals(StatusMachine.ERR_LOCKED, StatusMachine.dayOff(sent(), true, NOW));
    }

    @Test
    public void saveReconStaysClosedAndStoresCash() {
        StatusMachine.Day day = closed(1);
        day.netCents = 1_000L;
        day.manualTotalCents = 1_000L;
        assertNull(StatusMachine.saveRecon(day, 400L, 0L, 1_000L, NOW));
        assertEquals(StatusMachine.CLOSED, day.status);
        assertFalse(StatusMachine.balanced(day));
        assertEquals(Long.valueOf(NOW), day.reconSavedAt);
        assertEquals(Long.valueOf(400L), day.reconCashCents);

        day.reconCashCents = 1_000L;
        assertTrue(StatusMachine.balanced(day));
    }

    @Test
    public void saveReconIsForbiddenFromOpenPendingAndSent() {
        assertEquals(StatusMachine.ERR_STATUS, StatusMachine.saveRecon(open(1, 100L), 100L, 0L, 100L, NOW));
        assertEquals(StatusMachine.ERR_LOCKED, StatusMachine.saveRecon(pending(1), 100L, 0L, 100L, NOW));
        assertEquals(StatusMachine.ERR_LOCKED, StatusMachine.saveRecon(sent(), 0L, 0L, 0L, NOW));
    }

    @Test
    public void reopenClearsCloseDayOffAndRecon() {
        StatusMachine.Day closed = closed(2);
        closed.reconCashCents = 10L;
        assertNull(StatusMachine.reopen(closed, true, true));
        assertEquals(StatusMachine.OPEN, closed.status);
        assertFalse(closed.closed);
        assertNull(closed.closedAt);
        assertNull(closed.reconCashCents);
        assertNull(closed.manualTotalCents);

        StatusMachine.Day off = awaiting(0, true);
        off.dayOff = true;
        off.reconCashCents = 0L;
        off.manualTotalCents = 0L;
        assertNull(StatusMachine.reopen(off, true, false));
        assertEquals(StatusMachine.OPEN, off.status);
        assertFalse(off.dayOff);
        assertNull(off.manualTotalCents);
    }

    @Test
    public void reopenIsForbiddenFromTheWrongStatusOrAFullOpenList() {
        assertEquals(StatusMachine.ERR_STATUS, StatusMachine.reopen(open(1, 100L), true, true));
        assertEquals(StatusMachine.ERR_LOCKED, StatusMachine.reopen(pending(1), true, true));
        assertEquals(StatusMachine.ERR_LOCKED, StatusMachine.reopen(sent(), true, true));
        assertEquals(StatusMachine.ERR_DATE, StatusMachine.reopen(closed(1), false, true));
        StatusMachine.Day full = closed(3);
        assertEquals(StatusMachine.ERR_OPEN, StatusMachine.reopen(full, true, false));
        assertEquals(StatusMachine.CLOSED, full.status);
    }

    @Test
    public void submitOnlyAcceptsBalancedAwaitRecon() {
        StatusMachine.Day off = open(0, 0L);
        StatusMachine.dayOff(off, true, NOW);
        assertNull(StatusMachine.submit(off));
        assertEquals(StatusMachine.PENDING, off.status);

        StatusMachine.Day balanced = awaiting(1, true);
        assertNull(StatusMachine.submit(balanced));
        assertEquals(StatusMachine.PENDING, balanced.status);

        StatusMachine.Day uneven = awaiting(1, false);
        assertEquals(StatusMachine.ERR_BALANCE, StatusMachine.submit(uneven));
        assertEquals(StatusMachine.AWAIT_RECON, uneven.status);

        StatusMachine.Day closedBalanced = closed(1);
        closedBalanced.manualTotalCents = 100L;
        closedBalanced.reconCashCents = 100L;
        assertNull(StatusMachine.submit(closedBalanced));
        assertEquals(StatusMachine.PENDING, closedBalanced.status);

        StatusMachine.Day closedUnbalanced = closed(1);
        closedUnbalanced.manualTotalCents = 100L;
        closedUnbalanced.reconCashCents = 50L;
        assertEquals(StatusMachine.ERR_BALANCE, StatusMachine.submit(closedUnbalanced));

        assertEquals(StatusMachine.ERR_STATUS, StatusMachine.submit(open(1, 100L)));
        assertEquals(StatusMachine.ERR_LOCKED, StatusMachine.submit(pending(1)));
        assertEquals(StatusMachine.ERR_LOCKED, StatusMachine.submit(sent()));
    }

    @Test
    public void acceptedAndDuplicateLockAPendingPromo() {
        StatusMachine.Day accepted = pending(2);
        assertNull(StatusMachine.accepted(accepted, "batch-1", NOW, 900L, 2));
        assertEquals(StatusMachine.SENT, accepted.status);
        assertTrue(accepted.locked);
        assertEquals("batch-1", accepted.batchId);
        assertEquals(Long.valueOf(900L), accepted.serverTotalCents);
        assertEquals(Integer.valueOf(2), accepted.serverQty);

        StatusMachine.Day duplicate = pending(1);
        assertNull(StatusMachine.duplicate(duplicate, "batch-1", NOW, 100L, 1));
        assertEquals(StatusMachine.SENT, duplicate.status);
        assertTrue(duplicate.locked);

        assertEquals(StatusMachine.ERR_STATUS, StatusMachine.accepted(open(1, 100L), "b", NOW, 100L, 1));
        assertEquals(StatusMachine.ERR_STATUS, StatusMachine.duplicate(closed(1), "b", NOW, 100L, 1));
        StatusMachine.Day done = sent();
        assertEquals(StatusMachine.ERR_STATUS, StatusMachine.accepted(done, "other", NOW, 1L, 1));
        assertEquals(StatusMachine.SENT, done.status);
    }

    @Test
    public void promoLockedSplitsTheBatchAndARejectStaysPending() {
        StatusMachine.Day locked = pending(1);
        assertNull(StatusMachine.promoLocked(locked, true));
        assertEquals(StatusMachine.SENT, locked.status);
        assertTrue(locked.locked);

        StatusMachine.Day free = pending(1);
        assertNull(StatusMachine.promoLocked(free, false));
        assertEquals(StatusMachine.AWAIT_RECON, free.status);
        assertFalse(free.locked);

        assertEquals(StatusMachine.ERR_STATUS, StatusMachine.promoLocked(open(1, 100L), false));

        StatusMachine.Day rejected = pending(1);
        assertNull(StatusMachine.rejected(rejected));
        assertEquals(StatusMachine.PENDING, rejected.status);
        assertEquals(StatusMachine.ERR_STATUS, StatusMachine.rejected(awaiting(1, true)));
    }

    @Test
    public void fixReturnsPendingToOpenOrAwait() {
        StatusMachine.Day lines = pending(2);
        assertNull(StatusMachine.fix(lines, true));
        assertEquals(StatusMachine.OPEN, lines.status);
        assertFalse(lines.closed);

        StatusMachine.Day recon = pending(2);
        assertNull(StatusMachine.fix(recon, false));
        assertEquals(StatusMachine.AWAIT_RECON, recon.status);
        assertTrue(recon.closed);

        assertEquals(StatusMachine.ERR_STATUS, StatusMachine.fix(awaiting(1, true), false));
        assertEquals(StatusMachine.ERR_STATUS, StatusMachine.fix(sent(), true));
    }

    @Test
    public void theServerCanUnlockASentPromoOrMarkOneSent() {
        StatusMachine.Day unlocked = sent();
        assertNull(StatusMachine.serverUnlock(unlocked));
        assertEquals(StatusMachine.OPEN, unlocked.status);
        assertFalse(unlocked.locked);
        assertFalse(unlocked.closed);
        assertEquals(StatusMachine.ERR_STATUS, StatusMachine.serverUnlock(open(1, 100L)));
        StatusMachine.Day locked = sent();
        assertEquals(StatusMachine.ERR_LOCKED, StatusMachine.close(locked, true, NOW));
        assertEquals(StatusMachine.SENT, locked.status);

        StatusMachine.Day phone = open(1, 400L);
        assertNull(StatusMachine.serverSent(phone));
        assertEquals(StatusMachine.SENT, phone.status);
        assertTrue(phone.locked);

        StatusMachine.Day already = sent();
        assertNull(StatusMachine.serverSent(already));
        assertEquals(StatusMachine.SENT, already.status);
    }

    private static StatusMachine.Day open(int lines, long net) {
        StatusMachine.Day day = new StatusMachine.Day();
        day.lineCount = lines;
        day.netCents = net;
        return day;
    }

    private static StatusMachine.Day closed(int lines) {
        StatusMachine.Day day = open(lines, 100L);
        day.status = StatusMachine.CLOSED;
        day.closed = true;
        day.closedAt = NOW;
        return day;
    }

    private static StatusMachine.Day awaiting(int lines, boolean balanced) {
        StatusMachine.Day day = open(lines, 100L);
        day.status = StatusMachine.AWAIT_RECON;
        day.closed = true;
        day.manualTotalCents = 100L;
        day.reconCashCents = balanced ? 100L : 40L;
        day.reconCardCents = 0L;
        return day;
    }

    private static StatusMachine.Day pending(int lines) {
        StatusMachine.Day day = awaiting(lines, true);
        day.status = StatusMachine.PENDING;
        return day;
    }

    private static StatusMachine.Day sent() {
        StatusMachine.Day day = pending(1);
        day.status = StatusMachine.SENT;
        day.locked = true;
        return day;
    }
}
