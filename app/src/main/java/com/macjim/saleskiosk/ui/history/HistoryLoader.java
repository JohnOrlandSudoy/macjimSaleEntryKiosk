package com.macjim.saleskiosk.ui.history;

import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.data.api.KioskApi;
import com.macjim.saleskiosk.data.api.dto.HistoryResponse;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.entity.BusinessDayEntity;
import com.macjim.saleskiosk.data.db.entity.ClearRequestEntity;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;
import com.macjim.saleskiosk.data.db.entity.SaleLineEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import retrofit2.Response;

/** Reads one week from the dashboard when it matches, otherwise from Room. */
public final class HistoryLoader {

    private HistoryLoader() {
    }

    public static HistoryScreen load(AppDatabase db, KioskApi api, String weekKey, LocalDate today, boolean online) {
        LocalDate start = BusinessDates.mondayOf(weekKey);
        HistoryScreen screen = new HistoryScreen();
        if (start == null) {
            return screen;
        }
        LocalDate end = start.plusDays(6);
        List<String> statuses = new ArrayList<>();
        Map<String, List<HistoryRules.LocalPromo>> byDate = phonePromos(db, start, end, statuses);
        screen.clearBlock = HistoryRules.clearBlock(statuses);
        ClearRequestEntity request = db.clearRequestDao().latest(weekKey);
        if (request != null) {
            screen.clearStatus = request.status == null ? "" : request.status;
            screen.clearReason = request.reason == null ? "" : request.reason;
        }
        if (online && dashboard(db, api, weekKey, today, screen)) {
            return screen;
        }
        List<String> dates = new ArrayList<>(byDate.keySet());
        Collections.sort(dates);
        for (String iso : dates) {
            BusinessDayEntity day = db.businessDayDao().get(iso);
            String status = day == null || day.serverDayStatus == null ? "" : day.serverDayStatus;
            screen.days.add(HistoryRules.localDay(LocalDate.parse(iso), today, status, byDate.get(iso)));
        }
        screen.source = HistoryRules.PHONE;
        screen.netCents = HistoryRules.sumNet(screen.days);
        for (HistoryRules.DayRow day : screen.days) {
            screen.qty += day.qty;
            screen.cashCents += day.cashCents;
            screen.cardCents += day.cardCents;
        }
        return screen;
    }

    private static boolean dashboard(AppDatabase db, KioskApi api, String weekKey, LocalDate today,
                                     HistoryScreen screen) {
        StoreConfigEntity store = db.configDao().getStore();
        String code = store == null ? "" : store.storeCode;
        if (code.isEmpty()) {
            return false;
        }
        try {
            Response<HistoryResponse> response = api.history(code, weekKey).execute();
            if (!response.isSuccessful() || response.body() == null) {
                return false;
            }
            HistoryResponse body = response.body();
            if (body.weekKey != null && !body.weekKey.equals(weekKey)) {
                return false;
            }
            screen.source = HistoryRules.DASHBOARD;
            screen.cleared = body.cleared;
            if (body.weekTotals != null) {
                screen.netCents = HistoryRules.cents(body.weekTotals.netTotal);
                screen.qty = body.weekTotals.qtyTotal;
                screen.cashCents = HistoryRules.cents(body.weekTotals.cash);
                screen.cardCents = HistoryRules.cents(body.weekTotals.card);
            }
            if (body.days != null) {
                for (HistoryResponse.Day day : body.days) {
                    if (day != null && day.businessDate != null) {
                        screen.days.add(HistoryRules.dashboardDay(day, today));
                    }
                }
            }
            return true;
        } catch (IOException | RuntimeException e) {
            screen.days.clear();
            return false;
        }
    }

    private static Map<String, List<HistoryRules.LocalPromo>> phonePromos(AppDatabase db, LocalDate start,
                                                                          LocalDate end, List<String> statuses) {
        Map<String, String> names = new HashMap<>();
        List<PromoEntity> configured = db.configDao().promos();
        if (configured != null) {
            for (PromoEntity promo : configured) {
                names.put(promo.promoCode, promo.displayName);
            }
        }
        Map<String, List<HistoryRules.LocalPromo>> byDate = new HashMap<>();
        List<PromoDayEntity> days = db.promoDayDao().between(start.toString(), end.toString());
        if (days == null) {
            return byDate;
        }
        for (PromoDayEntity entity : days) {
            statuses.add(entity.status);
            HistoryRules.LocalPromo promo = new HistoryRules.LocalPromo();
            promo.code = entity.promoCode;
            String name = names.get(entity.promoCode);
            promo.name = name == null ? entity.promoCode : name;
            promo.status = entity.status;
            promo.dayOff = entity.dayOff;
            promo.lineCount = db.saleLineDao().countLines(entity.businessDate, entity.promoCode);
            promo.serverNetCents = entity.serverTotalCents;
            promo.serverQty = entity.serverQty;
            promo.cashCents = entity.reconCashCents;
            promo.cardCents = entity.reconCardCents;
            if (promo.lineCount > 0) {
                List<SaleLineEntity> lines = db.saleLineDao().linesForPromos(
                        entity.businessDate, Collections.singletonList(entity.promoCode));
                if (lines != null) {
                    for (SaleLineEntity line : lines) {
                        promo.lineNetCents += line.lineTotalCents;
                        promo.lineQty += line.qty;
                    }
                }
            }
            List<HistoryRules.LocalPromo> bucket = byDate.get(entity.businessDate);
            if (bucket == null) {
                bucket = new ArrayList<>();
                byDate.put(entity.businessDate, bucket);
            }
            bucket.add(promo);
        }
        return byDate;
    }
}
