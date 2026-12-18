package com.macjim.saleskiosk.ui.dsr;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.data.db.PromoDayWithTotals;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;
import com.macjim.saleskiosk.ui.common.BadgeKind;
import com.macjim.saleskiosk.ui.common.Initials;
import com.macjim.saleskiosk.ui.dsr.DsrRules.Actions;
import com.macjim.saleskiosk.ui.dsr.DsrRules.Border;
import com.macjim.saleskiosk.ui.dsr.DsrRules.ShownMoney;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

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
        assertFalse(closed.reopen);
    }

    @Test
    public void serverTotalFillsACardThatHasNoLocalLines() {
        assertEquals(994810L, DsrRules.shownCents(0, 0, 994810L));
        assertEquals(100L, DsrRules.shownCents(1, 100L, 994810L));
        assertEquals(2L, DsrRules.shownQty(0, 0, 2));
    }

    @Test
    public void pickDateAndDayHeaderUseTheSentPullTotal() {
        PromoDayWithTotals sent = promoRow("P-014", "SENT", 0, 0L, 994810L, 0L, 2);
        PromoDayWithTotals hidden = promoRow("P-021", "OPEN", 0, 0L, null, 0L, null);
        PromoDayWithTotals local = promoRow("P-018", "OPEN", 1, 100L, 994810L, 1L, 2);
        List<ShownMoney> amounts = DsrSnapshot.shownAmounts(Arrays.asList(sent, hidden, local));
        ShownMoney day = DsrRules.dayTotal(amounts);
        assertTrue(amounts.get(0).shown);
        assertEquals(994810L, amounts.get(0).cents);
        assertEquals(2L, amounts.get(0).qty);
        assertFalse(amounts.get(1).shown);
        assertEquals(100L, amounts.get(2).cents);
        assertEquals(1L, amounts.get(2).qty);
        assertEquals(994910L, day.cents);
        assertEquals(3L, day.qty);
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

    private static PromoDayWithTotals promoRow(String code, String status, int lineCount,
                                               long lineCents, Long serverCents, long lineQty,
                                               Integer serverQty) {
        PromoDayWithTotals row = new PromoDayWithTotals();
        row.day = new PromoDayEntity();
        row.day.promoCode = code;
        row.day.status = status;
        row.day.serverTotalCents = serverCents;
        row.day.serverQty = serverQty;
        row.lineCount = lineCount;
        row.netCents = lineCents;
        row.qty = lineQty;
        return row;
    }
}
