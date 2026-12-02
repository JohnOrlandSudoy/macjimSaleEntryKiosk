package com.macjim.saleskiosk.ui.history;

import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.core.Money;
import com.macjim.saleskiosk.core.StatusMachine;
import com.macjim.saleskiosk.data.api.dto.HistoryResponse;
import com.macjim.saleskiosk.ui.dsr.DsrRules;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Week chips, phone-versus-dashboard rows, and whether a week may be cleared. */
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
        public final String dayStatus;
        public final long netCents;
        public final long qty;
        public final long cashCents;
        public final long cardCents;
        public final boolean unsent;
        public final boolean canOpenSales;
        public final List<PromoBadge> promos;

        DayRow(LocalDate date, String label, String dayStatus, long netCents, long qty, long cashCents,
               long cardCents, boolean unsent, boolean canOpenSales, List<PromoBadge> promos) {
            this.date = date;
            this.label = label;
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

    /** Null when every promo-day is SENT. {@code unsent} or {@code empty} otherwise. */
    public static String clearBlock(List<String> statuses) {
        if (statuses == null || statuses.isEmpty()) {
            return EMPTY;
        }
        for (String status : statuses) {
            if (!StatusMachine.SENT.equals(status)) {
                return UNSENT;
            }
        }
        return null;
    }

    public static boolean unsent(String status) {
        return !StatusMachine.SENT.equals(status);
    }

    public static boolean editable(LocalDate date, LocalDate today) {
        return date != null && today != null
                && !date.isBefore(today.minusDays(7))
                && !date.isAfter(today);
    }

    public static DayRow localDay(LocalDate date, LocalDate today, String dayStatus, List<LocalPromo> promos) {
        long net = 0L;
        long qty = 0L;
        long cash = 0L;
        long card = 0L;
        boolean open = false;
        List<PromoBadge> badges = new ArrayList<>();
        if (promos != null) {
            for (LocalPromo promo : promos) {
                net += DsrRules.shownCents(promo.lineCount, promo.lineNetCents, promo.serverNetCents);
                qty += DsrRules.shownQty(promo.lineCount, promo.lineQty, promo.serverQty);
                cash += promo.cashCents == null ? 0L : promo.cashCents;
                card += promo.cardCents == null ? 0L : promo.cardCents;
                if (unsent(promo.status)) {
                    open = true;
                }
                String label = promo.name == null || promo.name.isEmpty() ? promo.code : promo.name;
                badges.add(new PromoBadge(label, promo.status, promo.dayOff));
            }
        }
        return new DayRow(date, BusinessDates.headerLabel(date), dayStatus == null ? "" : dayStatus,
                net, qty, cash, card, open, open && editable(date, today), badges);
    }

    public static DayRow dashboardDay(HistoryResponse.Day day, LocalDate today) {
        LocalDate date = LocalDate.parse(day.businessDate);
        List<PromoBadge> badges = new ArrayList<>();
        boolean open = false;
        if (day.promos != null) {
            for (HistoryResponse.Promo promo : day.promos) {
                String status = promo.status == null ? "" : promo.status;
                if (!"APPROVED".equals(status) && unsent(status)) {
                    open = true;
                }
                badges.add(new PromoBadge(promo.promoCode == null ? "" : promo.promoCode, status, promo.dayOff));
            }
        }
        return new DayRow(date, BusinessDates.headerLabel(date), day.dayStatus == null ? "" : day.dayStatus,
                cents(day.netTotal), day.qtyTotal, cents(day.cash), cents(day.card), open, false, badges);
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
