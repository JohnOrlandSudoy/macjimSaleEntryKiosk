package com.macjim.saleskiosk.ui.history;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.data.api.dto.HistoryResponse;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class HistoryRulesTest {

    @Test
    public void thisWeekAndEarlierMondays() {
        assertEquals(LocalDate.of(2026, 11, 23), BusinessDates.mondayOf("2026-W48"));
        List<HistoryRules.WeekChip> weeks = HistoryRules.recentWeeks(LocalDate.of(2026, 12, 2));
        assertEquals(8, weeks.size());
        assertEquals("This week", weeks.get(0).label);
        assertEquals("2026-W49", weeks.get(0).key);
        assertEquals(LocalDate.of(2026, 11, 30), weeks.get(0).start);
        assertEquals("2026-W48", weeks.get(1).key);
        assertEquals(LocalDate.of(2026, 11, 23), weeks.get(1).start);
    }

    @Test
    public void clearNeedsEveryPromoSent() {
        assertNull(HistoryRules.clearBlock(Arrays.asList("SENT", "SENT")));
        assertEquals("unsent", HistoryRules.clearBlock(Arrays.asList("SENT", "OPEN")));
        assertEquals("unsent", HistoryRules.clearBlock(Collections.singletonList("PENDING")));
        assertEquals("unsent", HistoryRules.clearBlock(Collections.singletonList("CLOSED")));
        assertEquals("unsent", HistoryRules.clearBlock(Collections.singletonList("AWAIT_RECON")));
        assertEquals("empty", HistoryRules.clearBlock(Collections.<String>emptyList()));
        assertEquals("empty", HistoryRules.clearBlock(null));
        assertFalse(HistoryRules.unsent("SENT"));
        assertTrue(HistoryRules.unsent("OPEN"));
    }

    @Test
    public void phoneDayUsesLinesThenSavedServerTotal() {
        LocalDate today = LocalDate.of(2026, 12, 2);
        HistoryRules.LocalPromo withLines = promo("L.SABUS", "OPEN", 1, 1000L, 1L, 994810L, 2);
        HistoryRules.DayRow lined = HistoryRules.localDay(
                today, today, "MATCHED", Collections.singletonList(withLines));
        assertEquals(1000L, lined.netCents);
        assertEquals(1L, lined.qty);
        assertTrue(lined.unsent);
        assertTrue(lined.canOpenSales);

        HistoryRules.LocalPromo serverOnly = promo("L.SABUS", "SENT", 0, 0L, 0L, 994810L, 2);
        serverOnly.cashCents = 5000L;
        HistoryRules.DayRow saved = HistoryRules.localDay(
                LocalDate.of(2026, 11, 25), today, "", Collections.singletonList(serverOnly));
        assertEquals(994810L, saved.netCents);
        assertEquals(2L, saved.qty);
        assertEquals(5000L, saved.cashCents);
        assertEquals(0L, saved.cardCents);
        assertFalse(saved.unsent);
        assertFalse(saved.canOpenSales);
        assertEquals(1000L + 994810L, HistoryRules.sumNet(Arrays.asList(lined, saved)));
    }

    @Test
    public void editableIsTheLastEightDays() {
        LocalDate today = LocalDate.of(2026, 12, 2);
        assertTrue(HistoryRules.editable(today, today));
        assertTrue(HistoryRules.editable(today.minusDays(7), today));
        assertFalse(HistoryRules.editable(today.minusDays(8), today));
        assertFalse(HistoryRules.editable(today.plusDays(1), today));
    }

    @Test
    public void dashboardApprovedIsNotUnsent() {
        assertEquals(12045550L, HistoryRules.cents("120455.50"));
        HistoryResponse.Day day = new HistoryResponse.Day();
        day.businessDate = "2026-11-23";
        day.netTotal = "9948.10";
        day.qtyTotal = 2;
        day.cash = "5000.00";
        day.card = "4948.10";
        day.dayStatus = "MATCHED";
        HistoryResponse.Promo approved = new HistoryResponse.Promo();
        approved.promoCode = "P-014";
        approved.status = "APPROVED";
        HistoryResponse.Promo off = new HistoryResponse.Promo();
        off.promoCode = "P-030";
        off.status = "APPROVED";
        off.dayOff = true;
        day.promos = Arrays.asList(approved, off);
        HistoryRules.DayRow row = HistoryRules.dashboardDay(day, LocalDate.of(2026, 12, 2));
        assertEquals(994810L, row.netCents);
        assertEquals(500000L, row.cashCents);
        assertFalse(row.unsent);
        assertFalse(row.canOpenSales);
        assertTrue(row.promos.get(1).dayOff);
    }

    private static HistoryRules.LocalPromo promo(String name, String status, int lines, long lineNet,
                                                 long lineQty, long serverNet, int serverQty) {
        HistoryRules.LocalPromo promo = new HistoryRules.LocalPromo();
        promo.code = "P-014";
        promo.name = name;
        promo.status = status;
        promo.lineCount = lines;
        promo.lineNetCents = lineNet;
        promo.lineQty = lineQty;
        promo.serverNetCents = serverNet;
        promo.serverQty = serverQty;
        return promo;
    }
}
