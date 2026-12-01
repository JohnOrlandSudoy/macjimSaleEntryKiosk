package com.macjim.saleskiosk.scanner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ScanDeliveryTest {

    @Test
    public void lockMasterAndNumericSheetsSwallow() {
        assertEquals(ScanDelivery.Action.SWALLOW,
                ScanDelivery.choose(ScanDelivery.Place.LOCK, true, true));
        assertEquals(ScanDelivery.Action.SWALLOW,
                ScanDelivery.choose(ScanDelivery.Place.MASTER, true, true));
        assertEquals(ScanDelivery.Action.SWALLOW,
                ScanDelivery.choose(ScanDelivery.Place.NUMERIC, false, true));
    }

    @Test
    public void anEmptyAddSheetFillsAndAFilledOneAsksToSave() {
        assertEquals(ScanDelivery.Action.FILL,
                ScanDelivery.choose(ScanDelivery.Place.ADD, true, true));
        assertEquals(ScanDelivery.Action.CONFIRM,
                ScanDelivery.choose(ScanDelivery.Place.ADD, false, true));
    }

    @Test
    public void dailySalesOpensWhenArmedAndHoldsOtherwise() {
        assertEquals(ScanDelivery.Action.OPEN,
                ScanDelivery.choose(ScanDelivery.Place.DSR, true, true));
        assertEquals(ScanDelivery.Action.HOLD,
                ScanDelivery.choose(ScanDelivery.Place.DSR, true, false));
        assertEquals(ScanDelivery.Action.IGNORE,
                ScanDelivery.choose(ScanDelivery.Place.OTHER, true, true));
    }

    @Test
    public void aHeldScanLastsTenSeconds() {
        assertTrue(ScanDelivery.held(10_000L, 10_000L));
        assertFalse(ScanDelivery.held(10_001L, 10_000L));
        assertEquals(10_000L, ScanDelivery.HOLD_MS);
    }
}
