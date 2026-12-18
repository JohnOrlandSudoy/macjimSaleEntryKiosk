package com.macjim.saleskiosk.data.repo;

import com.macjim.saleskiosk.core.Result;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.entity.ItemEntity;

import java.util.Arrays;
import java.util.Locale;

/**
 * Local item master only. The old /items pull was removed with the kiosk API.
 * Item entry is simplified further in Step A3.
 */
public final class ItemRepository {

    private final AppDatabase database;

    public ItemRepository(AppDatabase database) {
        this.database = database;
    }

    public Result<Integer> pullAllPages(String storeCode, String updatedSince) {
        return Result.ok(0);
    }

    /** Local barcode lookup only. */
    public Result<ItemEntity> lookup(String barcode) {
        if (barcode == null || barcode.trim().isEmpty()) {
            return Result.fail("not_found");
        }
        try {
            ItemEntity row = database.itemDao().findByBarcode(barcode.trim());
            if (row == null) {
                return Result.fail("not_found");
            }
            return Result.ok(row);
        } catch (RuntimeException e) {
            return Result.fail("storage");
        }
    }

    /** Seeds a few sample items when the catalog is empty (mock / first launch). */
    void ensureSamples() {
        if (database.itemDao().count() > 0) {
            return;
        }
        database.itemDao().upsertAll(Arrays.asList(
                sample("itm_88213", "0000017799132", "C-83-264AM", "C-83-264AM - BR-LV/MED",
                        "MCJIM", "BAG", 499900L),
                sample("itm_00002", "0000000000002", "STK-0002", "Item 2", "MCJIM", "BAG", 12000L),
                sample("itm_00003", "0000000000003", "STK-0003", "Item 3", "MONTEGANI", "PURSE_OTHERS", 13000L),
                sample("1826920", "0000001826920", "C-83-264AM", "C-83-264AM - BR-LV/MED",
                        "MCJIM", "BAG", 199900L)
        ));
    }

    private static ItemEntity sample(String id, String barcode, String stock, String name,
                                     String brand, String category, long cents) {
        ItemEntity row = new ItemEntity();
        row.itemId = id;
        row.barcode = barcode;
        row.stockNo = stock;
        row.name = name;
        row.nameLc = name.toLowerCase(Locale.US);
        row.brandCode = brand;
        row.categoryCode = category;
        row.systemPriceCents = cents;
        row.active = true;
        row.updatedAt = System.currentTimeMillis();
        return row;
    }
}
