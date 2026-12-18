package com.macjim.saleskiosk.data.repo;

import com.macjim.saleskiosk.core.Result;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.entity.BrandEntity;
import com.macjim.saleskiosk.data.db.entity.CashierEntity;
import com.macjim.saleskiosk.data.db.entity.CategoryEntity;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;

import java.util.Arrays;
import java.util.Collections;

/**
 * Local store config only. Remote config pull was removed with the old kiosk API;
 * promo sync from Joy's promo-list is Step A2.
 */
public final class ConfigRepository {

    private final AppDatabase database;

    public ConfigRepository(AppDatabase database) {
        this.database = database;
    }

    /** Ensures a usable store row exists. Returns whether defaults were applied. */
    public Result<Boolean> pull() {
        try {
            boolean created = ensureDefaults();
            return Result.ok(created);
        } catch (RuntimeException e) {
            return Result.fail("storage");
        }
    }

    boolean ensureDefaults() {
        boolean created = false;
        StoreConfigEntity store = database.configDao().getStore();
        if (store == null || store.storeCode == null || store.storeCode.isEmpty()) {
            StoreConfigEntity row = store == null ? new StoreConfigEntity() : store;
            row.id = 1;
            row.storeCode = "SJDM";
            row.storeName = "MCJIM LEATHER GALLERY";
            row.storeLocation = "SM City San Jose del Monte, Bulacan";
            row.businessTimezone = "Asia/Manila";
            row.configVersion = 17;
            row.discountOptions = "0,10,20";
            row.maxPromos = 8;
            row.maxLinesPerPromoDay = 64;
            row.maxOpenEntries = 40;
            row.editablePastDays = 7;
            row.pinMode = "LOCAL";
            row.updatedAt = System.currentTimeMillis();
            database.configDao().upsertStore(row);
            created = true;
        }
        if (database.configDao().brands().isEmpty()) {
            BrandEntity mcjim = new BrandEntity();
            mcjim.brandCode = "MCJIM";
            mcjim.name = "MCJIM";
            BrandEntity monte = new BrandEntity();
            monte.brandCode = "MONTEGANI";
            monte.name = "MONTEGANI";
            database.configDao().upsertBrands(Arrays.asList(mcjim, monte));
            created = true;
        }
        if (database.configDao().categories().isEmpty()) {
            database.configDao().upsertCategories(Arrays.asList(
                    category("BAG", "Bag", 1),
                    category("BELT", "Belt", 2),
                    category("WALLET", "Wallet", 3),
                    category("PURSE_OTHERS", "Purse/Others", 4)));
            created = true;
        }
        if (database.configDao().cashiers().isEmpty()) {
            CashierEntity april = new CashierEntity();
            april.cashierId = "C-01";
            april.name = "April Palanca";
            april.active = true;
            april.localOnly = true;
            CashierEntity dela = new CashierEntity();
            dela.cashierId = "C-02";
            dela.name = "M. Dela Cruz";
            dela.active = true;
            dela.localOnly = true;
            database.configDao().upsertCashiers(Arrays.asList(april, dela));
            created = true;
        }
        if (database.configDao().promos().isEmpty()) {
            database.configDao().upsertPromos(Arrays.asList(
                    promo("P-014", "L.SABUS", "Lorna Sabus", "HEAD", "MCJIM", 1),
                    promo("P-018", "E.PEREZ", "E. Perez", "MEMBER", "MCJIM", 2),
                    promo("P-021", "AILEEN", "Aileen", "MEMBER", "MONTEGANI", 3),
                    promo("P-022", "J.TRINIDAD", "J. Trinidad", "RELIEVER", "MCJIM", 4),
                    promo("P-030", "A.SOTERNA", "A. Soterna", "MEMBER", "MONTEGANI", 5),
                    promo("P-031", "L.CRUZ", "L. Cruz", "RELIEVER", "MCJIM", 6)));
            created = true;
        }
        return created;
    }

    private static CategoryEntity category(String code, String name, int sort) {
        CategoryEntity row = new CategoryEntity();
        row.categoryCode = code;
        row.name = name;
        row.sortOrder = sort;
        return row;
    }

    private static PromoEntity promo(String code, String display, String full, String role, String brand, int sort) {
        PromoEntity row = new PromoEntity();
        row.promoCode = code;
        row.displayName = display;
        row.fullName = full;
        row.role = role;
        row.brandCode = brand;
        row.active = true;
        row.sortOrder = sort;
        row.localOnly = true;
        return row;
    }
}
