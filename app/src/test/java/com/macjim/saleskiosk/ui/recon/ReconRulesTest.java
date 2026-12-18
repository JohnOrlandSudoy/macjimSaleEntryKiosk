package com.macjim.saleskiosk.ui.recon;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.macjim.saleskiosk.core.StatusMachine;
import com.macjim.saleskiosk.data.db.PromoDayWithTotals;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;
import com.macjim.saleskiosk.sync.DaySubmitStatus;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;

public class ReconRulesTest {

    @Test
    public void onlyABalancedClosedRowIsReady() {
        assertTrue(ReconRules.ready("CLOSED", 1000L, 1000L));
        assertFalse(ReconRules.ready("CLOSED", 1000L, 900L));
        assertFalse(ReconRules.ready("AWAIT_RECON", 1000L, 1000L));
        assertFalse(ReconRules.ready("CLOSED", 1000L, null));
        assertEquals(100L, ReconRules.difference(1000L, 900L));
    }

    @Test
    public void openRowsMustBeClosedBeforeRecon() {
        assertEquals(ReconRules.CLOSE_FIRST, ReconRules.editBlock("OPEN"));
        assertNull(ReconRules.editBlock("CLOSED"));
        assertEquals(ReconRules.BLOCKED, ReconRules.editBlock("AWAIT_RECON"));
        assertEquals(ReconRules.BLOCKED, ReconRules.editBlock("PENDING"));
        assertEquals(ReconRules.BLOCKED, ReconRules.editBlock("SENT"));
    }

    @Test
    public void theGrossBoxIsGreyUntilThePortalIsKnown() {
        assertEquals(ReconRules.GREY, ReconRules.grossBorder(null, null, 100L, 1L));
        assertEquals(ReconRules.GREEN, ReconRules.grossBorder(100L, 1, 100L, 1L));
        assertEquals(ReconRules.RED, ReconRules.grossBorder(90L, 1, 100L, 1L));
        assertEquals(ReconRules.RED, ReconRules.grossBorder(100L, 2, 100L, 1L));
    }

    @Test
    public void daySubmitNeedsLinesClosedMatchedDateAndNoPendingDay() {
        LocalDate today = LocalDate.of(2026, 11, 29);
        PromoDayWithTotals closed = promo("P1", StatusMachine.CLOSED, 2, 500L, 500L);
        assertTrue(ReconRules.canSubmitDay(
                2, null, "2026-11-29", today, Collections.singletonList(closed), true));

        PromoDayWithTotals open = promo("P2", StatusMachine.OPEN, 1, 100L, null);
        assertFalse(ReconRules.canSubmitDay(
                3, null, "2026-11-29", today, Arrays.asList(closed, open), true));

        assertFalse(ReconRules.canSubmitDay(
                2, DaySubmitStatus.PENDING, "2026-11-29", today, Collections.singletonList(closed), true));

        assertFalse(ReconRules.canSubmitDay(
                2, null, "2026-12-01", today, Collections.singletonList(closed), true));
    }

    private static PromoDayWithTotals promo(String code, String status, int lines,
                                            long net, Long cash) {
        PromoDayWithTotals row = new PromoDayWithTotals();
        row.day = new PromoDayEntity();
        row.day.promoCode = code;
        row.day.status = status;
        row.day.closed = StatusMachine.CLOSED.equals(status);
        row.day.reconCashCents = cash;
        row.day.manualTotalCents = net;
        row.lineCount = lines;
        row.netCents = net;
        return row;
    }
}