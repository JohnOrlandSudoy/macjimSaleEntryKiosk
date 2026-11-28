package com.macjim.saleskiosk.ui.dsr;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.ui.common.BadgeKind;
import com.macjim.saleskiosk.ui.common.Initials;
import com.macjim.saleskiosk.ui.dsr.DsrRules.Actions;
import com.macjim.saleskiosk.ui.dsr.DsrRules.Border;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;

public class DsrRulesTest {

    @Test
    public void initialsUseTheFirstLetterOfEachPart() {
        assertEquals("LS", Initials.of("L.SABUS"));
        assertEquals("JT", Initials.of("J.TRINIDAD"));
        assertEquals("AI", Initials.of("AILEEN"));
        assertEquals("", Initials.of(""));
    }

    @Test
    public void badgesUseStagingWords() {
        assertEquals("AWAIT RECON", BadgeKind.promo("AWAIT_RECON", false).label);
        assertEquals("DAY OFF", BadgeKind.promo("OPEN", true).label);
        assertEquals("SENT", BadgeKind.promo("SENT", false).label);
        assertEquals(BadgeKind.NO_DATA, BadgeKind.day("MATCHED", false));
        assertEquals(BadgeKind.AWAITING_PORTAL_DATA, BadgeKind.day("AWAITING_PORTAL_DATA", true));
    }

    @Test
    public void headerDateMatchesTheScreen() {
        assertEquals("Wed, Nov 25 2026", BusinessDates.headerLabel(LocalDate.of(2026, 11, 25)));
    }

    @Test
    public void sentCardIsLockedAndABareOpenRowStaysHidden() {
        assertFalse(DsrRules.shown(false, false, 0, "OPEN"));
        assertTrue(DsrRules.shown(true, false, 0, "OPEN"));
        assertTrue(DsrRules.shown(false, false, 0, "SENT"));
        Actions sent = DsrRules.actions("SENT", 0);
        assertFalse(sent.addItem);
        assertTrue(sent.locked);
        assertEquals(Border.GREEN, sent.border);
        Actions pending = DsrRules.actions("PENDING", 2);
        assertEquals(Border.YELLOW, pending.border);
        assertFalse(pending.close);
        Actions open = DsrRules.actions("OPEN", 2);
        assertTrue(open.close);
        assertFalse(open.dayOff);
        Actions empty = DsrRules.actions("OPEN", 0);
        assertTrue(empty.dayOff);
        assertFalse(empty.close);
        Actions closed = DsrRules.actions("CLOSED", 1);
        assertTrue(closed.addItem);
        assertTrue(closed.reopen);
    }

    @Test
    public void serverTotalFillsACardThatHasNoLocalLines() {
        assertEquals(994810L, DsrRules.shownCents(0, 0, 994810L));
        assertEquals(100L, DsrRules.shownCents(1, 100L, 994810L));
        assertEquals(2L, DsrRules.shownQty(0, 0, 2));
    }

    @Test
    public void countsAndStoreRules() {
        assertEquals("1 OPEN · 3 SENT", DsrRules.promoCounts(Arrays.asList("SENT", "OPEN", "SENT", "SENT")));
        assertEquals("", DsrRules.promoCounts(Collections.emptyList()));
        assertTrue(DsrRules.storeMatches("sjd", "SJDM", "MCJIM LEATHER GALLERY"));
        assertFalse(DsrRules.storeMatches("bag", "SJDM", "MCJIM LEATHER GALLERY"));
        assertNull(DsrRules.wrongStore("SJDM", "SJDM"));
        assertEquals("This device is registered to SJDM", DsrRules.wrongStore("SJDM", "OTHER"));
        assertTrue(DsrRules.tooMany(9, 8));
        assertFalse(DsrRules.tooMany(6, 8));
    }
}
