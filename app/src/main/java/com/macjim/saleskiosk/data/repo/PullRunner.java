package com.macjim.saleskiosk.data.repo;

import com.macjim.saleskiosk.core.AppClock;
import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.core.Money;
import com.macjim.saleskiosk.core.Result;
import com.macjim.saleskiosk.data.api.KioskApi;
import com.macjim.saleskiosk.data.api.dto.ClearResponse;
import com.macjim.saleskiosk.data.api.dto.DayDto;
import com.macjim.saleskiosk.data.api.dto.DaysResponse;
import com.macjim.saleskiosk.data.api.dto.HealthResponse;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.data.db.entity.BusinessDayEntity;
import com.macjim.saleskiosk.data.db.entity.ClearRequestEntity;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;
import com.macjim.saleskiosk.data.db.entity.SettingEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;

import java.io.IOException;
import java.time.LocalDate;
import java.time.OffsetDateTime;

import retrofit2.Response;

/**
 * health, config, items, the last 8 business days, then clear-request status.
 * {@link com.macjim.saleskiosk.sync.PullWorker} calls this. Tests call it directly.
 */
public final class PullRunner {

    private final KioskApi api;
    private final AppDatabase database;
    private final AppClock clock;
    private final ConfigRepository config;
    private final ItemRepository items;

    public PullRunner(KioskApi api, AppDatabase database, AppClock clock) {
        this.api = api;
        this.database = database;
        this.clock = clock;
        this.config = new ConfigRepository(api, database);
        this.items = new ItemRepository(api, database);
    }

    public Result<String> run() {
        try {
            Response<HealthResponse> health = api.health().execute();
            if (health.code() == 401) {
                return unauthorized();
            }
            if (!health.isSuccessful() || health.body() == null || !"ok".equals(health.body().status)) {
                return Result.fail("http");
            }
            Result<Boolean> configResult = config.pull();
            if (!configResult.isOk()) {
                if ("unauthorized".equals(configResult.error)) {
                    return unauthorized();
                }
                return Result.fail(configResult.error);
            }
            StoreConfigEntity store = database.configDao().getStore();
            String storeCode = store == null || store.storeCode.isEmpty() ? "SJDM" : store.storeCode;
            String since = database.settingDao().get(SettingKeys.ITEMS_UPDATED_SINCE);
            Result<Integer> itemResult = items.pullAllPages(storeCode, since == null ? "" : since);
            if (!itemResult.isOk()) {
                if ("unauthorized".equals(itemResult.error)) {
                    return unauthorized();
                }
                return Result.fail(itemResult.error);
            }
            LocalDate today = BusinessDates.todayManila(clock);
            Response<DaysResponse> days = api.days(storeCode, today.minusDays(7).toString(), today.toString()).execute();
            if (days.code() == 401) {
                return unauthorized();
            }
            if (!days.isSuccessful() || days.body() == null) {
                return Result.fail("http");
            }
            applyDays(days.body());
            Result<String> clears = processClears();
            if (!clears.isOk()) {
                return clears;
            }
            long now = clock.nowManila().toInstant().toEpochMilli();
            database.settingDao().put(new SettingEntity(SettingKeys.LAST_PULL_AT, Long.toString(now)));
            return Result.ok("ok");
        } catch (IOException e) {
            return Result.fail("offline");
        } catch (RuntimeException e) {
            return Result.fail("storage");
        }
    }

    private void applyDays(DaysResponse body) {
        long now = clock.nowManila().toInstant().toEpochMilli();
        if (body.days == null) {
            return;
        }
        for (DayDto day : body.days) {
            BusinessDayEntity row = database.businessDayDao().get(day.businessDate);
            if (row == null) {
                row = new BusinessDayEntity();
                row.businessDate = day.businessDate;
            }
            row.weekKey = BusinessDates.weekKey(LocalDate.parse(day.businessDate));
            row.serverDayStatus = day.dayStatus;
            row.portalAmountCents = cents(day.portalAmount);
            row.portalQty = day.portalQty;
            row.serverKioskAmountCents = cents(day.kioskAmount);
            row.serverKioskQty = day.kioskQty;
            row.batchId = day.batchId;
            row.statusFetchedAt = now;
            database.businessDayDao().upsert(row);
            if (day.promos == null) {
                continue;
            }
            for (DayDto.Promo promo : day.promos) {
                if ("NOT_RECEIVED".equals(promo.status)) {
                    continue;
                }
                PromoDayEntity promoDay = new PromoDayEntity();
                promoDay.businessDate = day.businessDate;
                promoDay.promoCode = promo.promoCode;
                promoDay.status = "APPROVED".equals(promo.status) || "SENT".equals(promo.status) ? "SENT" : promo.status;
                promoDay.locked = promo.locked || "SENT".equals(promoDay.status);
                promoDay.batchId = day.batchId;
                promoDay.sentAt = epoch(promo.sentAt);
                promoDay.serverTotalCents = cents(promo.serverTotal);
                promoDay.serverQty = promo.serverQty;
                promoDay.updatedAt = now;
                database.promoDayDao().applyServer(promoDay);
            }
        }
    }

    private Result<String> processClears() throws IOException {
        for (ClearRequestEntity row : database.clearRequestDao().queued()) {
            ClearRequests.Outcome sent = ClearRequests.send(database, api, row,
                    clock.nowManila().toInstant().toEpochMilli());
            if ("QUEUED".equals(sent.status)) {
                break;
            }
        }
        for (ClearRequestEntity row : database.clearRequestDao().awaitingServer()) {
            Response<ClearResponse> response = api.clearStatus(row.requestId).execute();
            if (response.code() == 401) {
                return unauthorized();
            }
            if (response.code() == 404 || !response.isSuccessful() || response.body() == null) {
                continue;
            }
            row.status = response.body().status == null ? row.status : response.body().status;
            row.updatedAt = clock.nowManila().toInstant().toEpochMilli();
            database.clearRequestDao().upsert(row);
            if ("APPROVED".equals(row.status)) {
                ClearArchive.apply(database, row.weekKey, clock.nowManila().toInstant().toEpochMilli());
            }
        }
        return Result.ok("ok");
    }

    private Result<String> unauthorized() {
        database.settingDao().put(new SettingEntity(SettingKeys.AUTH_REQUIRED, "true"));
        return Result.fail("unauthorized");
    }

    private static Long cents(String raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        return Money.toCentavos(Money.parse(raw));
    }

    private static Long epoch(String iso) {
        if (iso == null || iso.isEmpty()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(iso).toInstant().toEpochMilli();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
