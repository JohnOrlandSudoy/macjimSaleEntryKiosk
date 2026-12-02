package com.macjim.saleskiosk.pdf;

import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.core.StatusMachine;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.entity.BrandEntity;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;
import com.macjim.saleskiosk.sync.DayDataLoader;

import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Loads every promo on a date through {@link DayDataLoader}, then maps the PDF rows. */
public final class ReportLoader {

    private static final DateTimeFormatter TRANSACTION =
            DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter GENERATED =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US);

    private ReportLoader() {
    }

    public static ReportDocument load(AppDatabase db, String date, long now, String appVersion) {
        List<String> codes = new ArrayList<>();
        boolean any = false;
        boolean allSent = true;
        List<PromoDayEntity> days = db.promoDayDao().between(date, date);
        if (days != null) {
            for (PromoDayEntity day : days) {
                any = true;
                codes.add(day.promoCode);
                if (!StatusMachine.SENT.equals(day.status)) {
                    allSent = false;
                }
            }
        }
        DayDataLoader.Loaded loaded = DayDataLoader.load(db, date, codes, "pdf", now, appVersion);
        Map<String, String> promoNames = new HashMap<>();
        List<PromoEntity> promos = db.configDao().promos();
        if (promos != null) {
            for (PromoEntity promo : promos) {
                promoNames.put(promo.promoCode, promo.displayName);
            }
        }
        Map<String, String> brandNames = new HashMap<>();
        List<BrandEntity> brands = db.configDao().brands();
        if (brands != null) {
            for (BrandEntity brand : brands) {
                brandNames.put(brand.brandCode, brand.name);
            }
        }
        StoreConfigEntity store = db.configDao().getStore();
        ReportDocument document = new ReportDocument();
        document.businessDate = date;
        document.storeName = loaded.storeName;
        document.storeLocation = store == null || store.storeLocation == null ? "" : store.storeLocation;
        document.storeCode = loaded.input.storeCode;
        document.cashierName = loaded.cashierName == null || loaded.cashierName.isEmpty()
                ? "\u2014" : loaded.cashierName;
        document.transactionDate = TRANSACTION.format(LocalDate.parse(date));
        document.generated = Instant.ofEpochMilli(now).atZone(BusinessDates.MANILA).format(GENERATED)
                + " (Asia/Manila)";
        document.status = any && allSent ? "SENT" : "Not yet sent";
        document.appVersion = appVersion == null ? "" : appVersion;
        document.body = PdfRowMapper.map(loaded.input, promoNames, brandNames);
        return document;
    }
}
