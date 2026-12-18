package com.macjim.saleskiosk.core;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;

public class LimitsTest {

    private final LocalDate today = LocalDate.of(2026, 11, 28);

    @Test
    public void sixtyFourthLineIsAllowedAndTheNextIsBlocked() {
        assertTrue(Limits.canAddLine(63, 64));
        assertTrue(Limits.canAddLine(63, 0));
        assertFalse(Limits.canAddLine(64, 64));
        assertTrue(Limits.canAddLine(9, 10));
    }

    @Test
    public void firstLineOfANewPromoUsesTheOpenEntryCap() {
        assertTrue(Limits.canOpenAnother(39, 40, true));
        assertFalse(Limits.canOpenAnother(40, 40, true));
        assertTrue(Limits.canOpenAnother(40, 40, false));
        assertFalse(Limits.canOpenAnother(5, 5, true));
    }

    @Test
    public void datesStayInsideTheManilaWindow() {
        assertTrue(Limits.dateEditable(today, today));
        assertTrue(Limits.dateEditable(today.minusMonths(2), today));
        assertFalse(Limits.dateEditable(today.minusMonths(2).minusDays(1), today));
        assertFalse(Limits.dateEditable(today.plusDays(1), today));
        assertTrue(Limits.dateEditable(today.minusDays(3), today, 3));
        assertFalse(Limits.dateEditable(today.minusMonths(2).minusDays(1), today, 3));
    }

    @Test
    public void qtySearchAndDiscountsUseTheSpecCaps() {
        assertTrue(Limits.manualQty(1));
        assertTrue(Limits.manualQty(99));
        assertFalse(Limits.manualQty(0));
        assertFalse(Limits.manualQty(100));
        assertFalse(Limits.searchReady("a"));
        assertTrue(Limits.searchReady("ab"));
        assertArrayEquals(new int[] {0, 10, 20}, Limits.discountOptions(null));
        assertArrayEquals(new int[] {0, 10}, Limits.discountOptions("0,10"));
        assertEquals64();
    }

    private void assertEquals64() {
        assertTrue(Limits.lines(0) == 64);
        assertTrue(Limits.openEntries(0) == 40);
        assertTrue(Limits.pastDays(0) == 7);
        assertTrue(Limits.promos(0) == 8);
    }
}
