package com.macjim.saleskiosk.data.repo;

import com.macjim.saleskiosk.core.Money;
import com.macjim.saleskiosk.core.Result;
import com.macjim.saleskiosk.data.api.KioskApi;
import com.macjim.saleskiosk.data.api.dto.ItemDto;
import com.macjim.saleskiosk.data.api.dto.ItemsResponse;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.data.db.entity.ItemEntity;
import com.macjim.saleskiosk.data.db.entity.SettingEntity;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import retrofit2.Response;

/** Pulls every item page and stores prices as centavos. */
public final class ItemRepository {

    private final KioskApi api;
    private final AppDatabase database;

    public ItemRepository(KioskApi api, AppDatabase database) {
        this.api = api;
        this.database = database;
    }

    public Result<Integer> pullAllPages(String storeCode, String updatedSince) {
        try {
            String cursor = null;
            String serverTime = null;
            int saved = 0;
            for (int page = 0; page < 20; page++) {
                Response<ItemsResponse> response = api.items(storeCode, blankToNull(updatedSince), cursor, 50).execute();
                if (response.code() == 401) {
                    return Result.fail("unauthorized");
                }
                if (!response.isSuccessful() || response.body() == null) {
                    return Result.fail("http");
                }
                ItemsResponse body = response.body();
                List<ItemEntity> rows = new ArrayList<>();
                if (body.items != null) {
                    for (ItemDto dto : body.items) {
                        rows.add(toEntity(dto));
                    }
                }
                if (!rows.isEmpty()) {
                    database.itemDao().upsertAll(rows);
                    saved += rows.size();
                }
                serverTime = body.serverTime;
                if (body.nextCursor == null || body.nextCursor.isEmpty() || body.nextCursor.equals(cursor)) {
                    break;
                }
                cursor = body.nextCursor;
            }
            if (serverTime != null && !serverTime.isEmpty()) {
                database.settingDao().put(new SettingEntity(SettingKeys.ITEMS_UPDATED_SINCE, serverTime));
            }
            return Result.ok(saved);
        } catch (IOException e) {
            return Result.fail("offline");
        } catch (RuntimeException e) {
            return Result.fail("storage");
        }
    }

    /** Online barcode lookup. A miss is {@code not_found} and does not change the local list. */
    public Result<ItemEntity> lookup(String barcode) {
        try {
            Response<ItemDto> response = api.lookup(barcode).execute();
            if (response.code() == 404) {
                return Result.fail("not_found");
            }
            if (!response.isSuccessful() || response.body() == null) {
                return Result.fail("http");
            }
            ItemEntity row = toEntity(response.body());
            database.itemDao().upsertAll(Collections.singletonList(row));
            return Result.ok(row);
        } catch (IOException e) {
            return Result.fail("offline");
        } catch (RuntimeException e) {
            return Result.fail("http");
        }
    }

    private static ItemEntity toEntity(ItemDto dto) {
        ItemEntity row = new ItemEntity();
        row.itemId = dto.itemId == null ? "" : dto.itemId;
        row.barcode = dto.barcode == null ? "" : dto.barcode;
        row.stockNo = dto.stockNo == null ? "" : dto.stockNo;
        row.name = dto.name == null ? "" : dto.name;
        row.nameLc = row.name.toLowerCase(Locale.US);
        row.brandCode = dto.brandCode;
        row.categoryCode = dto.categoryCode;
        row.systemPriceCents = Money.toCentavos(Money.parse(dto.systemPrice));
        row.active = dto.active;
        row.updatedAt = epoch(dto.updatedAt);
        return row;
    }

    private static long epoch(String iso) {
        if (iso == null || iso.isEmpty()) {
            return 0L;
        }
        try {
            return OffsetDateTime.parse(iso).toInstant().toEpochMilli();
        } catch (RuntimeException e) {
            return 0L;
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isEmpty() ? null : value;
    }
}
