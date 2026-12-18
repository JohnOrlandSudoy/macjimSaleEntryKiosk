package com.macjim.saleskiosk.data.repo;

import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.core.Result;
import com.macjim.saleskiosk.data.api.DsrApi;
import com.macjim.saleskiosk.data.api.JoyErrorParser;
import com.macjim.saleskiosk.data.api.dto.PromoListItemDto;
import com.macjim.saleskiosk.data.api.dto.PromoListStoreDto;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;
import com.macjim.saleskiosk.data.db.entity.SettingEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;

import java.io.IOException;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import retrofit2.Response;

/** Joy promo-list sync and local promo cache. */
public final class PromoRepository {

    public static final class SyncResult {
        public final int count;
        public final String syncedAtIso;

        public SyncResult(int count, String syncedAtIso) {
            this.count = count;
            this.syncedAtIso = syncedAtIso == null ? "" : syncedAtIso;
        }
    }

    private final DsrApi api;
    private final AppDatabase database;

    public PromoRepository(DsrApi api, AppDatabase database) {
        this.api = api;
        this.database = database;
    }

    public List<PromoEntity> cached() {
        return database.configDao().promos();
    }

    public boolean needsSyncToday(LocalDate today) {
        String last = database.settingDao().get(SettingKeys.LAST_PROMO_SYNC_AT);
        String day = last == null || last.length() < 10 ? "" : last.substring(0, 10);
        return !PromoSync.syncedToday(day, today == null ? null : today.toString());
    }

    public Result<SyncResult> syncPromos(String storeCode) {
        String code = storeCode;
        if (code == null || code.trim().isEmpty()) {
            StoreConfigEntity store = database.configDao().getStore();
            code = store == null ? "" : store.storeCode;
        }
        if (code == null || code.trim().isEmpty()) {
            return Result.fail("store");
        }
        try {
            Response<List<PromoListStoreDto>> response = api.promoList(code.trim()).execute();
            if (response.code() == 401) {
                return Result.fail("unauthorized");
            }
            if (!response.isSuccessful() || response.body() == null) {
                String raw = response.errorBody() == null ? "" : response.errorBody().string();
                String message = JoyErrorParser.message(raw);
                return Result.fail(message.isEmpty() ? "http" : message);
            }
            List<PromoListItemDto> forStore = PromoSync.forStore(response.body(), code.trim());
            if (forStore == null) {
                return Result.fail("store");
            }
            List<PromoEntity> mapped = PromoSync.mapSorted(PromoSync.sortServer(forStore));
            List<PromoEntity> existing = database.configDao().promos();
            Set<String> withLines = codesWithLines(existing);
            List<PromoEntity> merged = PromoSync.merge(existing, mapped, withLines);
            database.runInTransaction(() -> {
                database.configDao().deleteServerPromos();
                if (!merged.isEmpty()) {
                    database.configDao().upsertPromos(merged);
                }
                return null;
            });
            long now = System.currentTimeMillis();
            String iso = BusinessDates.isoOffset(now);
            database.settingDao().put(new SettingEntity(SettingKeys.LAST_PROMO_SYNC_AT, iso));
            database.settingDao().put(new SettingEntity(SettingKeys.LAST_PROMO_SYNC_COUNT,
                    Integer.toString(mapped.size())));
            return Result.ok(new SyncResult(mapped.size(), iso));
        } catch (IOException e) {
            return Result.fail("offline");
        } catch (RuntimeException e) {
            return Result.fail("storage");
        }
    }

    /** Quiet sync when online and not yet done today. */
    public void syncIfNeeded(LocalDate today) {
        if (!needsSyncToday(today)) {
            return;
        }
        syncPromos(null);
    }

    public Result<Void> saveManual(String code, String name, String role, boolean creating) {
        try {
            List<PromoEntity> existing = database.configDao().promos();
            Set<String> codes = new HashSet<>();
            int active = 0;
            boolean wasActive = false;
            if (existing != null) {
                for (PromoEntity row : existing) {
                    codes.add(row.promoCode);
                    if (row.active) {
                        active++;
                    }
                    if (!creating && row.promoCode.equals(code == null ? "" : code.trim())) {
                        wasActive = row.active;
                    }
                }
            }
            String problem = PromoSync.manualProblem(code, name, role, creating, codes, active, wasActive);
            if (problem != null) {
                return Result.fail(problem);
            }
            if (!creating) {
                PromoEntity current = database.configDao().promo(code.trim());
                if (current == null) {
                    return Result.fail("missing");
                }
            }
            PromoEntity row = creating ? new PromoEntity() : database.configDao().promo(code.trim());
            if (row == null) {
                row = new PromoEntity();
            }
            row.promoCode = code.trim();
            row.displayName = name.trim();
            row.fullName = name.trim();
            row.role = PromoSync.normalizeRole(role);
            row.active = true;
            row.localOnly = true;
            if (creating) {
                row.sortOrder = existing == null ? 1 : existing.size() + 1;
            }
            database.configDao().upsertPromos(java.util.Collections.singletonList(row));
            return Result.ok(null);
        } catch (RuntimeException e) {
            return Result.fail("storage");
        }
    }

    public Result<Void> deleteManual(String code) {
        if (code == null || code.trim().isEmpty()) {
            return Result.fail("empty");
        }
        try {
            String trimmed = code.trim();
            if (database.saleLineDao().countForPromo(trimmed) > 0) {
                return Result.fail("lines");
            }
            database.configDao().deletePromo(trimmed);
            return Result.ok(null);
        } catch (RuntimeException e) {
            return Result.fail("storage");
        }
    }

    private Set<String> codesWithLines(List<PromoEntity> existing) {
        Set<String> codes = new HashSet<>();
        if (existing == null) {
            return codes;
        }
        for (PromoEntity row : existing) {
            if (row == null || row.promoCode == null || row.promoCode.isEmpty()) {
                continue;
            }
            if (database.saleLineDao().countForPromo(row.promoCode) > 0) {
                codes.add(row.promoCode);
            }
        }
        return codes;
    }
}
