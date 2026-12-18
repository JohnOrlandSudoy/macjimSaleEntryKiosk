package com.macjim.saleskiosk.ui.history;

import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.data.api.DsrApi;
import com.macjim.saleskiosk.data.api.dto.DayStatusDto;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.entity.BusinessDayEntity;
import com.macjim.saleskiosk.data.db.entity.ClearRequestEntity;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;
import com.macjim.saleskiosk.data.db.entity.SaleLineEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import retrofit2.Response;

/** Phone history plus Joy day-statuses portal chips when online. */
public final class HistoryLoader {

    private HistoryLoader() {
    }

    public static HistoryScreen load(AppDatabase db, DsrApi api, String weekKey, LocalDate today, boolean online) {
        LocalDate start = BusinessDates.mondayOf(weekKey);
        HistoryScreen screen = new HistoryScreen();
        if (start == null) {
            return screen;
        }
        LocalDate end = start.plusDays(6);
        Map<String, List<HistoryRules.LocalPromo>> byDate = phonePromos(db, start, end);
        Map<String, String> portalByDate = online ? fetchPortalStatuses(db, api, start, end) : Collections.emptyMap();

        List<HistoryRules.DayClearInfo> clearInfos = new ArrayList<>();
        List<String> dates = new ArrayList<>(byDate.keySet());
        Collections.sort(dates);
        for (String iso : dates) {
            BusinessDayEntity day = db.businessDayDao().get(iso);
            String submit = day == null || day.kioskSubmitStatus == null ? "" : day.kioskSubmitStatus;
            int lines = 0;
            List<HistoryRules.LocalPromo> promos = byDate.get(iso);
            if (promos != null) {
                for (HistoryRules.LocalPromo promo : promos) {
                    lines += promo.lineCount;
                }
            }
            clearInfos.add(new HistoryRules.DayClearInfo(lines, submit));
            String portal = portalByDate.containsKey(iso) ? portalByDate.get(iso) : null;
            screen.days.add(HistoryRules.localDay(LocalDate.parse(iso), today, submit, portal, online, promos));
        }
        screen.clearBlock = HistoryRules.clearBlock(clearInfos);

        ClearRequestEntity request = db.clearRequestDao().latest(weekKey);
        if (request != null) {
            screen.clearStatus = request.status == null ? "" : request.status;
            screen.clearReason = request.reason == null ? "" : request.reason;
            screen.cleared = "APPROVED".equals(screen.clearStatus);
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

    private static Map<String, String> fetchPortalStatuses(AppDatabase db, DsrApi api, LocalDate start,
                                                           LocalDate end) {
        Map<String, String> out = new HashMap<>();
        if (api == null || db == null) {
            return out;
        }
        StoreConfigEntity store = db.configDao().getStore();
        String code = store == null || store.storeCode == null ? "" : store.storeCode.trim();
        if (code.isEmpty()) {
            return out;
        }
        try {
            Response<List<DayStatusDto>> response = api.dayStatuses(
                    code, start.toString(), end.toString()).execute();
            if (!response.isSuccessful() || response.body() == null) {
                return out;
            }
            for (DayStatusDto row : response.body()) {
                if (row == null || row.date == null || row.date.isEmpty() || row.status == null) {
                    continue;
                }
                out.put(row.date, row.status);
                BusinessDayEntity day = db.businessDayDao().get(row.date);
                if (day != null) {
                    day.serverDayStatus = row.status;
                    db.businessDayDao().upsert(day);
                }
            }
        } catch (Exception ignored) {
            // Offline / transport — portal chips stay hidden.
        }
        return out;
    }

    private static Map<String, List<HistoryRules.LocalPromo>> phonePromos(AppDatabase db, LocalDate start,
                                                                          LocalDate end) {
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
