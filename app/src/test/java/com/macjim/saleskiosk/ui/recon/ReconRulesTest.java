package com.macjim.saleskiosk.ui.recon;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ReconRulesTest {

    @Test
    public void onlyABalancedAwaitReconRowIsReady() {
        assertTrue(ReconRules.ready("AWAIT_RECON", 1000L, 600L, 400L));
        assertFalse(ReconRules.ready("AWAIT_RECON", 1000L, 600L, 300L));
        assertFalse(ReconRules.ready("CLOSED", 1000L, 1000L, 0L));
        assertFalse(ReconRules.ready("AWAIT_RECON", 1000L, null, null));
        assertEquals(100L, ReconRules.difference(1000L, 600L, 300L));
    }

    @Test
    public void openRowsMustBeClosedBeforeRecon() {
        assertEquals(ReconRules.CLOSE_FIRST, ReconRules.editBlock("OPEN"));
        assertNull(ReconRules.editBlock("CLOSED"));
        assertNull(ReconRules.editBlock("AWAIT_RECON"));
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
    public void submitNeedsOneReadyPromoACashierAndARegisteredDevice() {
        assertFalse(ReconRules.canSubmit(0, true, true));
        assertFalse(ReconRules.canSubmit(1, false, true));
        assertFalse(ReconRules.canSubmit(1, true, false));
        assertTrue(ReconRules.canSubmit(1, true, true));
    }
}
