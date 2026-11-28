package com.macjim.saleskiosk.data.repo;

import com.macjim.saleskiosk.core.Result;
import com.macjim.saleskiosk.data.api.KioskApi;
import com.macjim.saleskiosk.data.api.dto.StoreConfigResponse;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.data.db.entity.BrandEntity;
import com.macjim.saleskiosk.data.db.entity.CashierEntity;
import com.macjim.saleskiosk.data.db.entity.CategoryEntity;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;
import com.macjim.saleskiosk.data.db.entity.SettingEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import retrofit2.Response;

/** Pulls store config. Rows marked local_only are left in place. */
public final class ConfigRepository {

    private final KioskApi api;
    private final AppDatabase database;

    public ConfigRepository(KioskApi api, AppDatabase database) {
        this.api = api;
        this.database = database;
    }

    /** {@code true} when a new config was saved. {@code false} on HTTP 304. */
    public Result<Boolean> pull() {
        try {
            StoreConfigEntity existing = database.configDao().getStore();
            String store = existing == null || existing.storeCode.isEmpty() ? "SJDM" : existing.storeCode;
            String etag = existing == null || existing.etag == null || existing.etag.isEmpty() ? null : existing.etag;
            Response<StoreConfigResponse> response = api.config(store, etag).execute();
            if (response.code() == 401) {
                return Result.fail("unauthorized");
            }
            if (response.code() == 304) {
                return Result.ok(false);
            }
            if (!response.isSuccessful() || response.body() == null) {
                return Result.fail("http");
            }
            apply(response.body(), response.headers().get("ETag"));
            return Result.ok(true);
        } catch (IOException e) {
            return Result.fail("offline");
        } catch (RuntimeException e) {
            return Result.fail("storage");
        }
    }

    private void apply(StoreConfigResponse body, String etag) {
        database.runInTransaction(() -> {
            Set<String> localPromos = new HashSet<>();
            for (PromoEntity promo : database.configDao().promos()) {
                if (promo.localOnly) {
                    localPromos.add(promo.promoCode);
                }
            }
            Set<String> localCashiers = new HashSet<>();
            for (CashierEntity cashier : database.configDao().cashiers()) {
                if (cashier.localOnly) {
                    localCashiers.add(cashier.cashierId);
                }
            }
            database.configDao().deleteServerPromos();
            database.configDao().deleteServerCashiers();
            database.configDao().deleteBrands();
            database.configDao().deleteCategories();

            List<PromoEntity> promos = new ArrayList<>();
            if (body.promos != null) {
                for (StoreConfigResponse.Promo dto : body.promos) {
                    if (localPromos.contains(dto.promoCode)) {
                        continue;
                    }
                    PromoEntity row = new PromoEntity();
                    row.promoCode = dto.promoCode;
                    row.displayName = dto.displayName == null ? "" : dto.displayName;
                    row.fullName = dto.fullName == null ? "" : dto.fullName;
                    row.role = dto.role == null ? "MEMBER" : dto.role;
                    row.brandCode = dto.brandCode;
                    row.active = dto.active;
                    row.sortOrder = dto.sortOrder;
                    row.localOnly = false;
                    promos.add(row);
                }
            }
            database.configDao().upsertPromos(promos);

            List<CashierEntity> cashiers = new ArrayList<>();
            if (body.cashiers != null) {
                for (StoreConfigResponse.Cashier dto : body.cashiers) {
                    if (localCashiers.contains(dto.cashierId)) {
                        continue;
                    }
                    CashierEntity row = new CashierEntity();
                    row.cashierId = dto.cashierId;
                    row.name = dto.name == null ? "" : dto.name;
                    row.active = dto.active;
                    row.localOnly = false;
                    cashiers.add(row);
                }
            }
            database.configDao().upsertCashiers(cashiers);

            List<BrandEntity> brands = new ArrayList<>();
            if (body.brands != null) {
                for (StoreConfigResponse.Brand dto : body.brands) {
                    BrandEntity row = new BrandEntity();
                    row.brandCode = dto.brandCode;
                    row.name = dto.name == null ? "" : dto.name;
                    brands.add(row);
                }
            }
            database.configDao().upsertBrands(brands);

            List<CategoryEntity> categories = new ArrayList<>();
            if (body.categories != null) {
                int order = 0;
                for (StoreConfigResponse.Category dto : body.categories) {
                    CategoryEntity row = new CategoryEntity();
                    row.categoryCode = dto.categoryCode;
                    row.name = dto.name == null ? "" : dto.name;
                    row.sortOrder = order++;
                    categories.add(row);
                }
            }
            database.configDao().upsertCategories(categories);

            StoreConfigEntity store = new StoreConfigEntity();
            store.id = 1;
            if (body.store != null) {
                store.storeCode = body.store.storeCode == null ? "" : body.store.storeCode;
                store.storeName = body.store.storeName == null ? "" : body.store.storeName;
                store.storeLocation = body.store.storeLocation == null ? "" : body.store.storeLocation;
                store.businessTimezone = body.store.businessTimezone == null ? "Asia/Manila" : body.store.businessTimezone;
            }
            store.configVersion = body.configVersion;
            store.discountOptions = join(body.discountOptions);
            if (body.limits != null) {
                store.maxPromos = body.limits.maxPromos;
                store.maxLinesPerPromoDay = body.limits.maxLinesPerPromoDay;
                store.maxOpenEntries = body.limits.maxOpenEntries;
                store.editablePastDays = body.limits.editablePastDays;
            }
            store.etag = etag;
            store.updatedAt = System.currentTimeMillis();
            applyPins(body.pinPolicy, store);
            database.configDao().upsertStore(store);
        });
    }

    private void applyPins(StoreConfigResponse.PinPolicy policy, StoreConfigEntity store) {
        if (policy == null || policy.mode == null || "LOCAL".equals(policy.mode)) {
            store.pinMode = "LOCAL";
            return;
        }
        store.pinMode = policy.mode;
        if (!"SERVER".equals(policy.mode)) {
            return;
        }
        if (policy.systemPin != null) {
            database.settingDao().put(new SettingEntity(SettingKeys.SYSTEM_PIN_HASH, policy.systemPin.hashB64));
            database.settingDao().put(new SettingEntity(SettingKeys.SYSTEM_PIN_SALT, policy.systemPin.saltB64));
            database.settingDao().put(new SettingEntity(SettingKeys.PIN_ITERATIONS, Integer.toString(policy.systemPin.iterations)));
        }
        if (policy.masterPin != null) {
            database.settingDao().put(new SettingEntity(SettingKeys.MASTER_PIN_HASH, policy.masterPin.hashB64));
            database.settingDao().put(new SettingEntity(SettingKeys.MASTER_PIN_SALT, policy.masterPin.saltB64));
            database.settingDao().put(new SettingEntity(SettingKeys.PIN_ITERATIONS, Integer.toString(policy.masterPin.iterations)));
        }
    }

    private static String join(List<Integer> options) {
        if (options == null || options.isEmpty()) {
            return "0,10,20";
        }
        StringBuilder csv = new StringBuilder();
        for (Integer option : options) {
            if (csv.length() > 0) {
                csv.append(',');
            }
            csv.append(option);
        }
        return csv.toString();
    }
}
