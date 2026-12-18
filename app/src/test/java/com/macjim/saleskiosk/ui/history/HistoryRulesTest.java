package com.macjim.saleskiosk.ui.history;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.sync.DaySubmitStatus;
import com.macjim.saleskiosk.ui.common.BadgeKind;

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
    public void mondayReminderAndLastWeekKey() {
        assertTrue(HistoryRules.mondayClearReminder(LocalDate.of(2026, 12, 14)));
        assertFalse(HistoryRules.mondayClearReminder(LocalDate.of(2026, 12, 15)));
        assertEquals("2026-W50", HistoryRules.lastWeekKey(LocalDate.of(2026, 12, 14)));
    }

    @Test
    public void clearNeedsSubmittedDaysWithLines() {
        assertNull(HistoryRules.clearBlock(Arrays.asList(
                new HistoryRules.DayClearInfo(2, DaySubmitStatus.SUBMITTED),
                new HistoryRules.DayClearInfo(1, DaySubmitStatus.SUBMITTED_ELSEWHERE))));
        assertEquals("unsent", HistoryRules.clearBlock(Collections.singletonList(
                new HistoryRules.DayClearInfo(1, DaySubmitStatus.PENDING))));
        assertEquals("unsent", HistoryRules.clearBlock(Collections.singletonList(
                new HistoryRules.DayClearInfo(1, DaySubmitStatus.REJECTED))));
        assertEquals("unsent", HistoryRules.clearBlock(Collections.singletonList(
                new HistoryRules.DayClearInfo(3, ""))));
        assertEquals("empty", HistoryRules.clearBlock(Collections.singletonList(
                new HistoryRules.DayClearInfo(0, DaySubmitStatus.SUBMITTED))));
        assertEquals("empty", HistoryRules.clearBlock(Collections.<HistoryRules.DayClearInfo>emptyList()));
        assertEquals("empty", HistoryRules.clearBlock(null));
    }

    @Test
    public void kioskDayBadgesCoverAllStates() {
        HistoryRules.LocalPromo open = promo("OPEN", 1);
        HistoryRules.LocalPromo closed = promo("CLOSED", 1);
        HistoryRules.LocalPromo sent = promo("SENT", 1);

        assertEquals(BadgeKind.IN_PROGRESS, HistoryRules.kioskDayBadge("", Collections.singletonList(open)));
        assertEquals(BadgeKind.PARTIAL, HistoryRules.kioskDayBadge("", Collections.singletonList(closed)));
        assertEquals(BadgeKind.PARTIAL, HistoryRules.kioskDayBadge("", Arrays.asList(open, closed)));
        assertEquals(BadgeKind.SENT, HistoryRules.kioskDayBadge("", Collections.singletonList(sent)));
        assertEquals(BadgeKind.SENT, HistoryRules.kioskDayBadge(DaySubmitStatus.SUBMITTED, Collections.singletonList(open)));
        assertEquals(BadgeKind.SENT, HistoryRules.kioskDayBadge(DaySubmitStatus.SUBMITTED_ELSEWHERE, null));
        assertEquals(BadgeKind.REJECTED, HistoryRules.kioskDayBadge(DaySubmitStatus.REJECTED, Collections.singletonList(closed)));
        assertEquals(BadgeKind.IN_PROGRESS, HistoryRules.kioskDayBadge(DaySubmitStatus.PENDING, Collections.singletonList(closed)));
    }

    @Test
    public void portalChipHidesWhenOfflineOrUnknown() {
        assertNull(BadgeKind.portalDay("for_matching", false));
        assertNull(BadgeKind.portalDay("", true));
        assertNull(BadgeKind.portalDay("mystery", true));
        assertEquals(BadgeKind.FOR_MATCHING, BadgeKind.portalDay("for_matching", true));
        assertEquals(BadgeKind.AWAITING_PORTAL_DATA, BadgeKind.portalDay("awaiting_portal_data", true));
        assertEquals(BadgeKind.MATCHED, BadgeKind.portalDay("MATCHED", true));
        assertEquals(BadgeKind.FORCED_MATCHED, BadgeKind.portalDay("forced-matched", true));
    }

    @Test
    public void phoneDayUsesLinesThenSavedServerTotal() {
        LocalDate today = LocalDate.of(2026, 12, 2);
        HistoryRules.LocalPromo withLines = promo("OPEN", 1);
        withLines.name = "L.SABUS";
        withLines.lineNetCents = 1000L;
        withLines.lineQty = 1L;
        withLines.serverNetCents = 994810L;
        withLines.serverQty = 2;
        HistoryRules.DayRow lined = HistoryRules.localDay(
                today, today, "", "matched", true, Collections.singletonList(withLines));
        assertEquals(1000L, lined.netCents);
        assertEquals(1L, lined.qty);
        assertTrue(lined.unsent);
        assertTrue(lined.canOpenSales);
        assertEquals(BadgeKind.IN_PROGRESS, lined.kioskBadge);
        assertEquals(BadgeKind.MATCHED, lined.portalBadge);

        HistoryRules.LocalPromo serverOnly = promo("SENT", 0);
        serverOnly.name = "L.SABUS";
        serverOnly.serverNetCents = 994810L;
        serverOnly.serverQty = 2;
        serverOnly.cashCents = 5000L;
        HistoryRules.DayRow saved = HistoryRules.localDay(
                LocalDate.of(2026, 11, 25), today, DaySubmitStatus.SUBMITTED, null, false,
                Collections.singletonList(serverOnly));
        assertEquals(994810L, saved.netCents);
        assertEquals(2L, saved.qty);
        assertEquals(5000L, saved.cashCents);
        assertFalse(saved.unsent);
        assertFalse(saved.canOpenSales);
        assertEquals(BadgeKind.SENT, saved.kioskBadge);
        assertNull(saved.portalBadge);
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

    private static HistoryRules.LocalPromo promo(String status, int lines) {
        HistoryRules.LocalPromo promo = new HistoryRules.LocalPromo();
        promo.code = "P-014";
        promo.name = "L.SABUS";
        promo.status = status;
        promo.lineCount = lines;
        return promo;
    }
}
