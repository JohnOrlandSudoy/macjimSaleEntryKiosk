package com.macjim.saleskiosk.ui.recon;

import com.macjim.saleskiosk.core.AppClock;
import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.PromoDayWithTotals;
import com.macjim.saleskiosk.data.db.entity.BusinessDayEntity;
import com.macjim.saleskiosk.data.db.entity.CashierEntity;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;
import com.macjim.saleskiosk.ui.dsr.DsrRules;
import com.macjim.saleskiosk.ui.dsr.DsrSnapshot;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** One date on the recon screen. */
public final class ReconSnapshot {

    public final String storeCode;
    public final String storeName;
    public final String dateLabel;
    public final String cashierId;
    public final String cashierName;
    public final long promoCents;
    public final long promoQty;
    public final Long portalCents;
    public final Integer portalQty;
    public final String grossBorder;
    public final long summaryCents;
    public final long summaryCash;
    public final long summaryCard;
    public final List<Row> rows;
    public final List<CashierChoice> cashiers;
    public final List<DsrSnapshot.DateChoice> dates;
    public final boolean registered;
    public final String kioskSubmitStatus;
    public final long totalLines;
    public final boolean submitReady;

    private ReconSnapshot(String storeCode, String storeName, String dateLabel, String cashierId,
                          String cashierName, long promoCents, long promoQty, Long portalCents,
                          Integer portalQty, String grossBorder, long summaryCents, long summaryCash,
                          long summaryCard, List<Row> rows, List<CashierChoice> cashiers,
                          List<DsrSnapshot.DateChoice> dates, boolean registered,
                          String kioskSubmitStatus, long totalLines, boolean submitReady) {
        this.storeCode = storeCode;
        this.storeName = storeName;
        this.dateLabel = dateLabel;
        this.cashierId = cashierId;
        this.cashierName = cashierName;
        this.promoCents = promoCents;
        this.promoQty = promoQty;
        this.portalCents = portalCents;
        this.portalQty = portalQty;
        this.grossBorder = grossBorder;
        this.summaryCents = summaryCents;
        this.summaryCash = summaryCash;
        this.summaryCard = summaryCard;
        this.rows = rows;
        this.cashiers = cashiers;
        this.dates = dates;
        this.registered = registered;
        this.kioskSubmitStatus = kioskSubmitStatus;
        this.totalLines = totalLines;
        this.submitReady = submitReady;
    }

    public static ReconSnapshot load(AppDatabase db, LocalDate date, boolean online, boolean registered,
                                     AppClock clock) {
        StoreConfigEntity store = db.configDao().getStore();
        BusinessDayEntity day = db.businessDayDao().get(date.toString());
        Map<String, PromoEntity> promos = new HashMap<>();
        List<PromoEntity> configured = db.configDao().promos();
        if (configured != null) {
            for (PromoEntity promo : configured) {
                promos.put(promo.promoCode, promo);
            }
        }
        long summary = 0L;
        long cash = 0L;
        long card = 0L;
        List<Row> rows = new ArrayList<>();
        List<PromoDayWithTotals> stored = db.promoDayDao().listDay(date.toString());
        if (stored != null) {
            stored.sort((left, right) -> Integer.compare(order(promos, left), order(promos, right)));
            for (PromoDayWithTotals row : stored) {
                if (row.day == null) {
                    continue;
                }
                DsrRules.ShownMoney money = DsrRules.shownMoney(
                        row.day.pinned, row.day.dayOff, row.lineCount, row.day.status,
                        row.netCents, row.day.serverTotalCents, row.qty, row.day.serverQty);
                if (!money.shown) {
                    continue;
                }
                summary += money.cents;
                long rowCash = row.day.reconCashCents == null ? 0L : row.day.reconCashCents;
                long rowCard = row.day.reconCardCents == null ? 0L : row.day.reconCardCents;
                cash += rowCash;
                card += rowCard;
                if ("SENT".equals(row.day.status)) {
                    continue;
                }
                if (row.lineCount < 1 || row.day.dayOff) {
                    continue;
                }
                long rowTotal = row.day.manualTotalCents != null ? row.day.manualTotalCents : money.cents;
                PromoEntity promo = promos.get(row.day.promoCode);
                rows.add(new Row(
                        row.day.promoCode,
                        promo == null || promo.displayName.isEmpty() ? row.day.promoCode : promo.displayName,
                        row.day.status,
                        row.day.dayOff,
                        row.lineCount,
                        money.qty,
                        rowTotal,
                        row.day.reconCashCents,
                        row.day.reconCardCents));
            }
        }
        String cashierId = day == null || day.cashierId == null ? "" : day.cashierId;
        String cashierName = "";
        List<CashierChoice> cashiers = new ArrayList<>();
        List<CashierEntity> people = db.configDao().cashiers();
        if (people != null) {
            for (CashierEntity person : people) {
                if (!person.active && !person.cashierId.equals(cashierId)) {
                    continue;
                }
                cashiers.add(new CashierChoice(person.cashierId, person.name == null ? "" : person.name));
                if (person.cashierId.equals(cashierId)) {
                    cashierName = person.name == null ? "" : person.name;
                }
            }
        }
        long promoCents = db.saleLineDao().sumForDate(date.toString());
        long promoQty = db.saleLineDao().qtyForDate(date.toString());
        long totalLines = promoQty;
        Long portalCents = day == null ? null : day.portalAmountCents;
        Integer portalQty = day == null ? null : day.portalQty;
        String kioskSubmitStatus = day == null || day.kioskSubmitStatus == null ? "" : day.kioskSubmitStatus;
        boolean submitReady = ReconRules.canSubmitDay(
                totalLines,
                kioskSubmitStatus.isEmpty() ? null : kioskSubmitStatus,
                date.toString(),
                BusinessDates.todayManila(clock),
                stored,
                registered);
        return new ReconSnapshot(
                store == null || store.storeCode == null ? "" : store.storeCode,
                store == null || store.storeName == null ? "" : store.storeName,
                BusinessDates.headerLabel(date),
                cashierId,
                cashierName,
                promoCents,
                promoQty,
                portalCents,
                portalQty,
                ReconRules.grossBorder(portalCents, portalQty, promoCents, promoQty),
                summary,
                cash,
                card,
                rows,
                cashiers,
                DsrSnapshot.dateChoices(db, clock, online),
                registered,
                kioskSubmitStatus,
                totalLines,
                submitReady);
    }

    private static int order(Map<String, PromoEntity> promos, PromoDayWithTotals row) {
        PromoEntity promo = promos.get(row.day.promoCode);
        return promo == null ? Integer.MAX_VALUE : promo.sortOrder;
    }

    public static final class Row {
        public final String promoCode;
        public final String name;
        public final String status;
        public final boolean dayOff;
        public final int lineCount;
        public final long qty;
        public final long netCents;
        public final Long cashCents;
        public final Long cardCents;

        public Row(String promoCode, String name, String status, boolean dayOff, int lineCount, long qty,
                   long netCents, Long cashCents, Long cardCents) {
            this.promoCode = promoCode;
            this.name = name;
            this.status = status;
            this.dayOff = dayOff;
            this.lineCount = lineCount;
            this.qty = qty;
            this.netCents = netCents;
            this.cashCents = cashCents;
            this.cardCents = cardCents;
        }

        public boolean ready() {
            return ReconRules.ready(status, netCents, cashCents);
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
}
