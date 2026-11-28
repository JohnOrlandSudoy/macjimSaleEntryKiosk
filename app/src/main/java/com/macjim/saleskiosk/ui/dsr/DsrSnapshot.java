package com.macjim.saleskiosk.ui.dsr;

import com.macjim.saleskiosk.core.AppClock;
import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.PromoDayWithTotals;
import com.macjim.saleskiosk.data.db.entity.BusinessDayEntity;
import com.macjim.saleskiosk.data.db.entity.CashierEntity;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;
import com.macjim.saleskiosk.data.db.entity.SaleLineEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;
import com.macjim.saleskiosk.ui.common.BadgeKind;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** One read of the daily sales screen. */
public final class DsrSnapshot {

    public final boolean storageError;
    public final String storeCode;
    public final String storeName;
    public final String dateLabel;
    public final BadgeKind dayStatus;
    public final long netCents;
    public final long qty;
    public final String cashierId;
    public final String cashierName;
    public final List<CashierChoice> cashiers;
    public final List<PromoCard> cards;
    public final boolean tooManyPromos;
    public final int maxPromos;
    public final List<DateChoice> dates;

    private DsrSnapshot(boolean storageError, String storeCode, String storeName, String dateLabel,
                        BadgeKind dayStatus, long netCents, long qty, String cashierId, String cashierName,
                        List<CashierChoice> cashiers, List<PromoCard> cards, boolean tooManyPromos,
                        int maxPromos, List<DateChoice> dates) {
        this.storageError = storageError;
        this.storeCode = storeCode;
        this.storeName = storeName;
        this.dateLabel = dateLabel;
        this.dayStatus = dayStatus;
        this.netCents = netCents;
        this.qty = qty;
        this.cashierId = cashierId;
        this.cashierName = cashierName;
        this.cashiers = cashiers;
        this.cards = cards;
        this.tooManyPromos = tooManyPromos;
        this.maxPromos = maxPromos;
        this.dates = dates;
    }

    public static DsrSnapshot failed() {
        return new DsrSnapshot(true, "", "", "", BadgeKind.NO_DATA, 0, 0, "", "",
                Collections.emptyList(), Collections.emptyList(), false, 8, Collections.emptyList());
    }

    public static DsrSnapshot load(AppDatabase db, LocalDate date, boolean online, AppClock clock) {
        StoreConfigEntity store = db.configDao().getStore();
        List<PromoEntity> promos = db.configDao().promos();
        List<CashierEntity> cashierRows = db.configDao().cashiers();
        String iso = date.toString();
        List<PromoDayWithTotals> dayRows = db.promoDayDao().listDay(iso);
        List<SaleLineEntity> lines = db.saleLineDao().linesForDate(iso);
        BusinessDayEntity business = db.businessDayDao().get(iso);

        Map<String, PromoEntity> byCode = new HashMap<>();
        int active = 0;
        if (promos != null) {
            for (PromoEntity promo : promos) {
                byCode.put(promo.promoCode, promo);
                if (promo.active) {
                    active++;
                }
            }
        }
        Map<String, List<SaleLineEntity>> linesByPromo = new HashMap<>();
        if (lines != null) {
            for (SaleLineEntity line : lines) {
                List<SaleLineEntity> bucket = linesByPromo.get(line.promoCode);
                if (bucket == null) {
                    bucket = new ArrayList<>();
                    linesByPromo.put(line.promoCode, bucket);
                }
                bucket.add(line);
            }
        }
        List<PromoCard> cards = new ArrayList<>();
        List<DsrRules.ShownMoney> amounts = shownAmounts(dayRows);
        DsrRules.ShownMoney dayMoney = DsrRules.dayTotal(amounts);
        int amountIndex = 0;
        if (dayRows != null) {
            for (PromoDayWithTotals row : dayRows) {
                if (row.day == null) {
                    continue;
                }
                DsrRules.ShownMoney money = amounts.get(amountIndex++);
                if (!money.shown) {
                    continue;
                }
                PromoEntity promo = byCode.get(row.day.promoCode);
                List<SaleLineEntity> cardLines = linesByPromo.get(row.day.promoCode);
                if (cardLines == null) {
                    cardLines = Collections.emptyList();
                } else {
                    cardLines.sort((left, right) -> Integer.compare(left.seq, right.seq));
                }
                cards.add(new PromoCard(
                        row.day.promoCode,
                        promo == null ? row.day.promoCode : promo.displayName,
                        promo == null ? "" : promo.role,
                        promo == null ? Integer.MAX_VALUE : promo.sortOrder,
                        row.day.status,
                        row.day.dayOff,
                        row.lineCount,
                        money.cents,
                        money.qty,
                        cardLines,
                        DsrRules.actions(row.day.status, row.lineCount)));
            }
        }
        cards.sort((left, right) -> {
            int order = Integer.compare(left.sortOrder, right.sortOrder);
            if (order != 0) {
                return order;
            }
            return left.promoCode.compareTo(right.promoCode);
        });

        int max = store == null || store.maxPromos <= 0 ? 8 : store.maxPromos;
        String cashierId = business == null || business.cashierId == null ? "" : business.cashierId;
        String cashierName = "";
        List<CashierChoice> cashierChoices = new ArrayList<>();
        if (cashierRows != null) {
            for (CashierEntity cashier : cashierRows) {
                if (!cashier.active && !cashier.cashierId.equals(cashierId)) {
                    continue;
                }
                cashierChoices.add(new CashierChoice(cashier.cashierId, cashier.name));
                if (cashier.cashierId.equals(cashierId)) {
                    cashierName = cashier.name;
                }
            }
        }
        String status = business == null ? null : business.serverDayStatus;
        return new DsrSnapshot(
                false,
                store == null ? "" : store.storeCode,
                store == null ? "" : store.storeName,
                BusinessDates.headerLabel(date),
                BadgeKind.day(status, online),
                dayMoney.cents,
                dayMoney.qty,
                cashierId,
                cashierName,
                cashierChoices,
                cards,
                DsrRules.tooMany(active, max),
                max,
                dateChoices(db, clock, online));
    }

    private static List<DateChoice> dateChoices(AppDatabase db, AppClock clock, boolean online) {
        List<BusinessDates.SelectableDate> days = BusinessDates.selectableDates(clock);
        String from = days.get(days.size() - 1).date.toString();
        String to = days.get(0).date.toString();
        Map<String, String> statusByDate = new HashMap<>();
        List<BusinessDayEntity> stored = db.businessDayDao().range(from, to);
        if (stored != null) {
            for (BusinessDayEntity day : stored) {
                statusByDate.put(day.businessDate, day.serverDayStatus);
            }
        }
        Map<String, List<String>> promoStatus = new HashMap<>();
        List<PromoDayEntity> promoDays = db.promoDayDao().between(from, to);
        if (promoDays != null) {
            for (PromoDayEntity promoDay : promoDays) {
                List<String> bucket = promoStatus.get(promoDay.businessDate);
                if (bucket == null) {
                    bucket = new ArrayList<>();
                    promoStatus.put(promoDay.businessDate, bucket);
                }
                bucket.add(promoDay.status);
            }
        }
        List<DateChoice> choices = new ArrayList<>();
        for (BusinessDates.SelectableDate day : days) {
            String iso = day.date.toString();
            DsrRules.ShownMoney money = DsrRules.dayTotal(shownAmounts(db.promoDayDao().listDay(iso)));
            choices.add(new DateChoice(
                    day.date,
                    day.label,
                    BadgeKind.day(statusByDate.get(iso), online),
                    money.cents,
                    money.qty,
                    DsrRules.promoCounts(promoStatus.get(iso))));
        }
        return choices;
    }

    /** Card amounts for one date. The day header and Pick Date both sum this list. */
    static List<DsrRules.ShownMoney> shownAmounts(List<PromoDayWithTotals> rows) {
        List<DsrRules.ShownMoney> amounts = new ArrayList<>();
        if (rows == null) {
            return amounts;
        }
        for (PromoDayWithTotals row : rows) {
            if (row.day == null) {
                continue;
            }
            amounts.add(cardMoney(row));
        }
        return amounts;
    }

    private static DsrRules.ShownMoney cardMoney(PromoDayWithTotals row) {
        return DsrRules.shownMoney(
                row.day.pinned, row.day.dayOff, row.lineCount, row.day.status,
                row.netCents, row.day.serverTotalCents, row.qty, row.day.serverQty);
    }

    public static final class PromoCard {
        public final String promoCode;
        public final String displayName;
        public final String role;
        public final int sortOrder;
        public final String status;
        public final boolean dayOff;
        public final int lineCount;
        public final long netCents;
        public final long qty;
        public final List<SaleLineEntity> lines;
        public final DsrRules.Actions actions;

        public PromoCard(String promoCode, String displayName, String role, int sortOrder, String status,
                         boolean dayOff, int lineCount, long netCents, long qty, List<SaleLineEntity> lines,
                         DsrRules.Actions actions) {
            this.promoCode = promoCode;
            this.displayName = displayName;
            this.role = role;
            this.sortOrder = sortOrder;
            this.status = status;
            this.dayOff = dayOff;
            this.lineCount = lineCount;
            this.netCents = netCents;
            this.qty = qty;
            this.lines = lines;
            this.actions = actions;
        }
    }

    public static final class CashierChoice {
        public final String id;
        public final String name;

        public CashierChoice(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    public static final class DateChoice {
        public final LocalDate date;
        public final String label;
        public final BadgeKind status;
        public final long netCents;
        public final long qty;
        public final String promoCounts;

        public DateChoice(LocalDate date, String label, BadgeKind status, long netCents, long qty,
                          String promoCounts) {
            this.date = date;
            this.label = label;
            this.status = status;
            this.netCents = netCents;
            this.qty = qty;
            this.promoCounts = promoCounts;
        }
    }
}
