package com.macjim.saleskiosk.sync;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SyncApplyTest {

    @Test
    public void classifiesJoyValidateSalesErrors() {
        assertEquals(SyncApply.HttpKind.ACCEPTED, SyncApply.classify(201, ""));
        assertEquals(SyncApply.HttpKind.SUBMITTED_ELSEWHERE,
                SyncApply.classify(409, "Sales for this date already exist"));
        assertEquals(SyncApply.HttpKind.PORTAL_LOCKED, SyncApply.classify(409, "Day finalized"));
        assertEquals(SyncApply.HttpKind.RETRY, SyncApply.classify(409, "Request being processed"));
        assertEquals(SyncApply.HttpKind.VALIDATION_REJECTED, SyncApply.classify(400, "Invalid barcode"));
        assertEquals(SyncApply.HttpKind.PORTAL_LOCKED, SyncApply.classify(400, "Use the old DSR app"));
        assertEquals(SyncApply.HttpKind.RETRY, SyncApply.classify(500, "error"));
        assertEquals(SyncApply.HttpKind.RETRY, SyncApply.classify(429, "rate"));
    }
}