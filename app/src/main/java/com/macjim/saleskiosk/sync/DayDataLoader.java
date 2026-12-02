package com.macjim.saleskiosk.sync;

import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.data.db.entity.BusinessDayEntity;
import com.macjim.saleskiosk.data.db.entity.CashierEntity;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;
import com.macjim.saleskiosk.data.db.entity.SaleLineEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** One read of the rows BatchBuilder and the recon screen share. */
public final class DayDataLoader {

    public static final class PromoLine {
        public final String name;
        public final String code;
        public final boolean dayOff;
        public final int qty;
        public final long netCents;
        public final long cashCents;
        public final long cardCents;

        PromoLine(String name, String code, boolean dayOff, int qty, long netCents,
                  long cashCents, long cardCents) {
            this.name = name;
            this.code = code;
            this.dayOff = dayOff;
            this.qty = qty;
            this.netCents = netCents;
            this.cashCents = cashCents;
            this.cardCents = cardCents;
        }
    }

    public static final class Loaded {
        public final BatchBuilder.Input input;
        public final String storeName;
        public final String cashierName;
        public final List<PromoLine> promos;

        Loaded(BatchBuilder.Input input, String storeName, String cashierName, List<PromoLine> promos) {
            this.input = input;
            this.storeName = storeName;
            this.cashierName = cashierName;
            this.promos = promos;
        }
    }

    private DayDataLoader() {
    }

    public static Loaded load(AppDatabase db, String date, List<String> codes, String idempotencyKey,
                              long submittedAt, String appVersion) {
        StoreConfigEntity store = db.configDao().getStore();
        BusinessDayEntity day = db.businessDayDao().get(date);
        LocalDate parsed = LocalDate.parse(date);
        BatchBuilder.Input input = new BatchBuilder.Input();
        input.idempotencyKey = idempotencyKey;
        input.storeCode = store == null || store.storeCode == null ? "" : store.storeCode;
        input.businessDate = date;
        input.weekKey = day != null && day.weekKey != null && !day.weekKey.isEmpty()
                ? day.weekKey : BusinessDates.weekKey(parsed);
        String device = db.settingDao().get(SettingKeys.DEVICE_ID);
        input.deviceId = device == null ? "" : device;
        input.appVersion = appVersion == null ? "" : appVersion;
        input.cashierId = day == null || day.cashierId == null ? "" : day.cashierId;
        input.submittedAt = submittedAt;
        input.configVersion = store == null ? 0 : store.configVersion;
        Map<String, PromoEntity> promos = new HashMap<>();
        List<PromoEntity> configured = db.configDao().promos();
        if (configured != null) {
            for (PromoEntity promo : configured) {
                promos.put(promo.promoCode, promo);
            }
        }
        Map<String, List<SaleLineEntity>> byPromo = new HashMap<>();
        List<SaleLineEntity> lines = db.saleLineDao().linesForPromos(date, codes);
        if (lines != null) {
            for (SaleLineEntity line : lines) {
                List<SaleLineEntity> bucket = byPromo.get(line.promoCode);
                if (bucket == null) {
                    bucket = new ArrayList<>();
                    byPromo.put(line.promoCode, bucket);
                }
                bucket.add(line);
            }
        }
        List<PromoLine> rows = new ArrayList<>();
        if (codes != null) {
            for (String code : codes) {
                PromoDayEntity promoDay = db.promoDayDao().get(date, code);
                if (promoDay == null) {
                    continue;
                }
                PromoEntity promo = promos.get(code);
                BatchBuilder.PromoIn item = new BatchBuilder.PromoIn();
                item.promoCode = code;
                item.sortOrder = promo == null ? 0 : promo.sortOrder;
                item.dayOff = promoDay.dayOff;
                item.closedAt = promoDay.closedAt;
                item.manualTotalCents = promoDay.manualTotalCents;
                item.reconCashCents = promoDay.reconCashCents;
                item.reconCardCents = promoDay.reconCardCents;
                List<SaleLineEntity> own = byPromo.get(code);
                int qty = 0;
                long net = 0L;
                if (own != null && !promoDay.dayOff) {
                    for (SaleLineEntity line : own) {
                        item.lines.add(toLine(line));
                        qty += line.qty;
                        net += line.lineTotalCents;
                    }
                }
                input.promos.add(item);
                long cash = promoDay.reconCashCents == null ? 0L : promoDay.reconCashCents;
                long card = promoDay.reconCardCents == null ? 0L : promoDay.reconCardCents;
                String name = promo == null || promo.displayName.isEmpty() ? code : promo.displayName;
                rows.add(new PromoLine(name, code, promoDay.dayOff, qty, net, cash, card));
            }
        }
        String cashierName = "";
        if (day != null && day.cashierId != null) {
            List<CashierEntity> cashiers = db.configDao().cashiers();
            if (cashiers != null) {
                for (CashierEntity cashier : cashiers) {
                    if (day.cashierId.equals(cashier.cashierId)) {
                        cashierName = cashier.name == null ? "" : cashier.name;
                    }
                }
            }
        }
        String storeName = store == null || store.storeName == null ? "" : store.storeName;
        return new Loaded(input, storeName, cashierName, rows);
    }

    private static BatchBuilder.LineIn toLine(SaleLineEntity line) {
        BatchBuilder.LineIn out = new BatchBuilder.LineIn();
        out.lineId = line.lineId;
        out.seq = line.seq;
        out.itemId = line.itemId;
        out.barcode = line.barcode;
        out.stockNo = line.stockNo;
        out.itemName = line.itemName;
        out.brandCode = line.brandCode;
        out.categoryCode = line.categoryCode;
        out.categoryName = line.categoryName;
        out.qty = line.qty;
        out.systemPriceCents = line.systemPriceCents;
        out.unitPriceCents = line.unitPriceCents;
        out.discountPct = line.discountPct;
        out.discountAmountCents = line.discountAmountCents;
        out.lineTotalCents = line.lineTotalCents;
        out.customerStatus = line.customerStatus;
        out.customerProfile = line.customerProfile;
        out.entryMethod = line.entryMethod;
        out.unknownItem = line.unknownItem;
        out.createdAt = line.createdAt;
        out.updatedAt = line.updatedAt;
        return out;
    }
}
