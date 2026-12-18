package com.macjim.saleskiosk.data.repo;

import com.macjim.saleskiosk.core.Result;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.entity.BrandEntity;
import com.macjim.saleskiosk.data.db.entity.CategoryEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;

import java.util.Arrays;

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
        // Promos come from Joy promo-list sync (A2) or manual Settings entry.
        // Cashiers are no longer seeded from the removed kiosk config pull.
        return created;
    }

    private static CategoryEntity category(String code, String name, int sort) {
        CategoryEntity row = new CategoryEntity();
        row.categoryCode = code;
        row.name = name;
        row.sortOrder = sort;
        return row;
    }
}
