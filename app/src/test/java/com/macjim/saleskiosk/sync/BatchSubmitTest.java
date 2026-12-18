package com.macjim.saleskiosk.sync;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BatchSubmitTest {

    @Test
    public void pendingDayBlocksResubmit() {
        assertTrue(DaySubmitStatus.blocksResubmit(DaySubmitStatus.PENDING));
        assertFalse(DaySubmitStatus.allowsSubmit(DaySubmitStatus.PENDING));
    }

    @Test
    public void rejectedDayAllowsResubmitWithNewKey() {
        assertTrue(DaySubmitStatus.allowsSubmit(DaySubmitStatus.REJECTED));
        assertFalse(DaySubmitStatus.blocksResubmit(DaySubmitStatus.REJECTED));
    }
}