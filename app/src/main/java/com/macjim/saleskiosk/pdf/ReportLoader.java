package com.macjim.saleskiosk.pdf;

import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.entity.BusinessDayEntity;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;
import com.macjim.saleskiosk.sync.DayDataLoader;
import com.macjim.saleskiosk.sync.DaySubmitStatus;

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
        List<PromoDayEntity> days = db.promoDayDao().between(date, date);
        if (days != null) {
            for (PromoDayEntity day : days) {
                codes.add(day.promoCode);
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
        StoreConfigEntity store = db.configDao().getStore();
        BusinessDayEntity business = db.businessDayDao().get(date);
        String submit = business == null || business.kioskSubmitStatus == null
                ? "" : business.kioskSubmitStatus;
        ReportDocument document = new ReportDocument();
        document.businessDate = date;
        document.storeName = loaded.storeName;
        document.storeLocation = store == null || store.storeLocation == null ? "" : store.storeLocation;
        document.storeCode = loaded.input.storeCode;
        document.transactionDate = TRANSACTION.format(LocalDate.parse(date));
        document.generated = Instant.ofEpochMilli(now).atZone(BusinessDates.MANILA).format(GENERATED)
                + " (Asia/Manila)";
        document.status = DaySubmitStatus.SUBMITTED.equals(submit)
                || DaySubmitStatus.SUBMITTED_ELSEWHERE.equals(submit)
                ? "SENT" : "Not yet sent";
        document.appVersion = appVersion == null ? "" : appVersion;
        document.body = PdfRowMapper.map(loaded.input, promoNames);
        return document;
    }
}