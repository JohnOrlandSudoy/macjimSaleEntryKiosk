package com.macjim.saleskiosk.ui.history;

import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.core.Money;
import com.macjim.saleskiosk.core.StatusMachine;
import com.macjim.saleskiosk.data.api.dto.HistoryResponse;
import com.macjim.saleskiosk.sync.DaySubmitStatus;
import com.macjim.saleskiosk.ui.common.BadgeKind;
import com.macjim.saleskiosk.ui.dsr.DsrRules;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Week chips, kiosk/portal day badges, and whether a week may be cleared locally. */
public final class HistoryRules {

    public static final int WEEK_COUNT = 8;
    public static final String DASHBOARD = "Dashboard";
    public static final String PHONE = "On this phone";
    public static final String UNSENT = "unsent";
    public static final String EMPTY = "empty";

    private static final DateTimeFormatter CHIP =
            DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);

    public static final class WeekChip {
        public final String key;
        public final LocalDate start;
        public final LocalDate end;
        public final String label;

        WeekChip(String key, LocalDate start, LocalDate end, String label) {
            this.key = key;
            this.start = start;
            this.end = end;
            this.label = label;
        }
    }

    public static final class LocalPromo {
        public String code = "";
        public String name = "";
        public String status = "";
        public boolean dayOff;
        public int lineCount;
        public long lineNetCents;
        public long lineQty;
        public Long serverNetCents;
        public Integer serverQty;
        public Long cashCents;
        public Long cardCents;
    }

    /** One calendar day for clear-week gating (only days with lines matter). */
    public static final class DayClearInfo {
        public final int lineCount;
        public final String submitStatus;

        public DayClearInfo(int lineCount, String submitStatus) {
            this.lineCount = lineCount;
            this.submitStatus = submitStatus == null ? "" : submitStatus;
        }
    }

    public static final class PromoBadge {
        public final String label;
        public final String status;
        public final boolean dayOff;

        PromoBadge(String label, String status, boolean dayOff) {
            this.label = label;
            this.status = status;
            this.dayOff = dayOff;
        }
    }

    public static final class DayRow {
        public final LocalDate date;
        public final String label;
        public final BadgeKind kioskBadge;
        public final BadgeKind portalBadge;
        public final String dayStatus;
        public final long netCents;
        public final long qty;
        public final long cashCents;
        public final long cardCents;
        public final boolean unsent;
        public final boolean canOpenSales;
        public final List<PromoBadge> promos;

        DayRow(LocalDate date, String label, BadgeKind kioskBadge, BadgeKind portalBadge,
               String dayStatus, long netCents, long qty, long cashCents, long cardCents,
               boolean unsent, boolean canOpenSales, List<PromoBadge> promos) {
            this.date = date;
            this.label = label;
            this.kioskBadge = kioskBadge;
            this.portalBadge = portalBadge;
            this.dayStatus = dayStatus;
            this.netCents = netCents;
            this.qty = qty;
            this.cashCents = cashCents;
            this.cardCents = cardCents;
            this.unsent = unsent;
            this.canOpenSales = canOpenSales;
            this.promos = promos;
        }
    }

    private HistoryRules() {
    }

    /** This week first, then earlier weeks. Eight chips. */
    public static List<WeekChip> recentWeeks(LocalDate today) {
        List<WeekChip> weeks = new ArrayList<>();
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        for (int i = 0; i < WEEK_COUNT; i++) {
            LocalDate start = monday.minusWeeks(i);
            LocalDate end = start.plusDays(6);
            String label = i == 0 ? "This week" : CHIP.format(start);
            weeks.add(new WeekChip(BusinessDates.weekKey(start), start, end, label));
        }
        return weeks;
    }

    /** True on Monday — show “clear last week?” reminder. */
    public static boolean mondayClearReminder(LocalDate today) {
        return today != null && today.getDayOfWeek() == DayOfWeek.MONDAY;
    }

    /** ISO week key for the week before {@code today}'s week. */
    public static String lastWeekKey(LocalDate today) {
        if (today == null) {
            return "";
        }
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return BusinessDates.weekKey(monday.minusWeeks(1));
    }

    /**
     * Null when every day that has lines is SUBMITTED or SUBMITTED_ELSEWHERE.
     * {@link #UNSENT} or {@link #EMPTY} otherwise.
     */
    public static String clearBlock(List<DayClearInfo> days) {
        if (days == null || days.isEmpty()) {
            return EMPTY;
        }
        boolean any = false;
        for (DayClearInfo day : days) {
            if (day == null || day.lineCount <= 0) {
                continue;
            }
            any = true;
            if (!DaySubmitStatus.SUBMITTED.equals(day.submitStatus)
                    && !DaySubmitStatus.SUBMITTED_ELSEWHERE.equals(day.submitStatus)) {
                return UNSENT;
            }
        }
        return any ? null : EMPTY;
    }

    /** V2-style day badge from submit status + promo rows that have lines. */
    public static BadgeKind kioskDayBadge(String submitStatus, List<LocalPromo> promos) {
        if (DaySubmitStatus.REJECTED.equals(submitStatus)) {
            return BadgeKind.REJECTED;
        }
        if (DaySubmitStatus.SUBMITTED.equals(submitStatus)
                || DaySubmitStatus.SUBMITTED_ELSEWHERE.equals(submitStatus)) {
            return BadgeKind.SENT;
        }
        if (DaySubmitStatus.PENDING.equals(submitStatus)) {
            return BadgeKind.IN_PROGRESS;
        }
        boolean anyLines = false;
        boolean allSent = true;
        boolean anyReady = false;
        if (promos != null) {
            for (LocalPromo promo : promos) {
                if (promo == null || promo.lineCount <= 0) {
                    continue;
                }
                anyLines = true;
                String status = promo.status == null ? "" : promo.status;
                if (!StatusMachine.SENT.equals(status)) {
                    allSent = false;
                }
                if (StatusMachine.CLOSED.equals(status) || StatusMachine.AWAIT_RECON.equals(status)) {
                    anyReady = true;
                }
            }
        }
        if (!anyLines) {
            return BadgeKind.IN_PROGRESS;
        }
        if (allSent) {
            return BadgeKind.SENT;
        }
        if (anyReady) {
            return BadgeKind.PARTIAL;
        }
        return BadgeKind.IN_PROGRESS;
    }

    public static boolean unsent(BadgeKind kioskBadge) {
        return kioskBadge != BadgeKind.SENT;
    }

    public static boolean editable(LocalDate date, LocalDate today) {
        return date != null && today != null
                && !date.isBefore(today.minusDays(7))
                && !date.isAfter(today);
    }

    public static DayRow localDay(LocalDate date, LocalDate today, String submitStatus,
                                  String portalStatus, boolean online, List<LocalPromo> promos) {
        long net = 0L;
        long qty = 0L;
        long cash = 0L;
        long card = 0L;
        List<PromoBadge> badges = new ArrayList<>();
        if (promos != null) {
            for (LocalPromo promo : promos) {
                net += DsrRules.shownCents(promo.lineCount, promo.lineNetCents, promo.serverNetCents);
                qty += DsrRules.shownQty(promo.lineCount, promo.lineQty, promo.serverQty);
                cash += promo.cashCents == null ? 0L : promo.cashCents;
                card += promo.cardCents == null ? 0L : promo.cardCents;
                String label = promo.name == null || promo.name.isEmpty() ? promo.code : promo.name;
                badges.add(new PromoBadge(label, promo.status, promo.dayOff));
            }
        }
        BadgeKind kiosk = kioskDayBadge(submitStatus, promos);
        BadgeKind portal = BadgeKind.portalDay(portalStatus, online);
        boolean open = unsent(kiosk);
        return new DayRow(date, BusinessDates.headerLabel(date), kiosk, portal,
                portalStatus == null ? "" : portalStatus, net, qty, cash, card,
                open, open && editable(date, today), badges);
    }

    public static DayRow dashboardDay(HistoryResponse.Day day, LocalDate today) {
        LocalDate date = LocalDate.parse(day.businessDate);
        List<PromoBadge> badges = new ArrayList<>();
        List<LocalPromo> locals = new ArrayList<>();
        if (day.promos != null) {
            for (HistoryResponse.Promo promo : day.promos) {
                String status = promo.status == null ? "" : promo.status;
                badges.add(new PromoBadge(promo.promoCode == null ? "" : promo.promoCode, status, promo.dayOff));
                LocalPromo local = new LocalPromo();
                local.code = promo.promoCode == null ? "" : promo.promoCode;
                local.status = "APPROVED".equals(status) ? StatusMachine.SENT : status;
                local.dayOff = promo.dayOff;
                local.lineCount = 1;
                locals.add(local);
            }
        }
        String portal = day.dayStatus == null ? "" : day.dayStatus;
        BadgeKind kiosk = kioskDayBadge(DaySubmitStatus.SUBMITTED, locals);
        return new DayRow(date, BusinessDates.headerLabel(date), kiosk, BadgeKind.portalDay(portal, true),
                portal, cents(day.netTotal), day.qtyTotal, cents(day.cash), cents(day.card),
                false, false, badges);
    }

    public static long cents(String money) {
        if (money == null || money.isEmpty()) {
            return 0L;
        }
        try {
            return Money.toCentavos(Money.parse(money));
        } catch (RuntimeException e) {
            return 0L;
        }
    }

    public static long sumNet(List<DayRow> days) {
        long net = 0L;
        if (days != null) {
            for (DayRow day : days) {
                net += day.netCents;
            }
        }
        return net;
    }
}
