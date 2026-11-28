package com.macjim.saleskiosk.ui.dsr;

import com.macjim.saleskiosk.core.Limits;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.entity.BrandEntity;
import com.macjim.saleskiosk.data.db.entity.CategoryEntity;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;
import com.macjim.saleskiosk.data.db.entity.SaleLineEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;
import com.macjim.saleskiosk.ui.dsr.LineForm.Gate;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

/** Store lists and the promo-day gate for one line sheet. */
final class LineContext {

    final String displayName;
    final String date;
    final String promoCode;
    final String defaultBrand;
    final List<BrandEntity> brands;
    final List<CategoryEntity> categories;
    final int[] discounts;
    final SaleLineEntity line;
    private final StoreConfigEntity store;
    private final PromoDayEntity day;
    private final int existingLines;
    private final int openEntries;
    private final LocalDate today;

    private LineContext(String displayName, String date, String promoCode, String defaultBrand,
                        List<BrandEntity> brands, List<CategoryEntity> categories, int[] discounts,
                        SaleLineEntity line, StoreConfigEntity store, PromoDayEntity day,
                        int existingLines, int openEntries, LocalDate today) {
        this.displayName = displayName == null ? "" : displayName;
        this.date = date == null ? "" : date;
        this.promoCode = promoCode == null ? "" : promoCode;
        this.defaultBrand = defaultBrand == null ? "" : defaultBrand;
        this.brands = brands == null ? Collections.emptyList() : brands;
        this.categories = categories == null ? Collections.emptyList() : categories;
        this.discounts = discounts == null ? new int[] {0, 10, 20} : discounts;
        this.line = line;
        this.store = store;
        this.day = day;
        this.existingLines = existingLines;
        this.openEntries = openEntries;
        this.today = today;
    }

    static LineContext forPromo(AppDatabase db, String date, String promoCode, LocalDate today) {
        PromoEntity promo = findPromo(db, promoCode);
        PromoDayEntity day = db.promoDayDao().get(date, promoCode);
        return build(db, date, promoCode, promo, day, null, today);
    }

    static LineContext forLine(AppDatabase db, String lineId, LocalDate today) {
        SaleLineEntity line = db.saleLineDao().getById(lineId);
        if (line == null) {
            return build(db, "", "", null, null, null, today);
        }
        PromoEntity promo = findPromo(db, line.promoCode);
        PromoDayEntity day = db.promoDayDao().get(line.businessDate, line.promoCode);
        return build(db, line.businessDate, line.promoCode, promo, day, line, today);
    }

    Gate gate(boolean adding) {
        LocalDate parsed = date.isEmpty() ? null : LocalDate.parse(date);
        int maxLines = Limits.lines(store == null ? 0 : store.maxLinesPerPromoDay);
        int maxOpen = Limits.openEntries(store == null ? 0 : store.maxOpenEntries);
        int past = Limits.pastDays(store == null ? 0 : store.editablePastDays);
        boolean locked = day != null && day.locked;
        String status = day == null || day.status == null ? "" : day.status;
        return new Gate(adding, status, locked, existingLines, maxLines, openEntries, maxOpen,
                parsed, today, past);
    }

    boolean readOnly() {
        Gate gate = gate(false);
        if (gate.locked || "PENDING".equals(gate.status) || "SENT".equals(gate.status)) {
            return true;
        }
        return !"OPEN".equals(gate.status);
    }

    String categoryName(String code) {
        if (code == null) {
            return "";
        }
        for (CategoryEntity category : categories) {
            if (code.equals(category.categoryCode)) {
                return category.name == null ? "" : category.name;
            }
        }
        return "";
    }

    private static LineContext build(AppDatabase db, String date, String promoCode, PromoEntity promo,
                                     PromoDayEntity day, SaleLineEntity line, LocalDate today) {
        StoreConfigEntity store = db.configDao().getStore();
        List<BrandEntity> brands = db.configDao().brands();
        List<CategoryEntity> categories = db.configDao().categories();
        int lines = date == null || date.isEmpty() ? 0 : db.saleLineDao().countLines(date, promoCode);
        int open = db.promoDayDao().countOpenEntries();
        String name = promo == null ? promoCode : promo.displayName;
        String brand = promo == null || promo.brandCode == null ? "" : promo.brandCode;
        int[] discounts = Limits.discountOptions(store == null ? null : store.discountOptions);
        return new LineContext(name, date, promoCode, brand, brands, categories, discounts, line,
                store, day, lines, open, today);
    }

    private static PromoEntity findPromo(AppDatabase db, String promoCode) {
        List<PromoEntity> promos = db.configDao().promos();
        if (promos == null || promoCode == null) {
            return null;
        }
        for (PromoEntity promo : promos) {
            if (promoCode.equals(promo.promoCode)) {
                return promo;
            }
        }
        return null;
    }
}
