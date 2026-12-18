package com.macjim.saleskiosk.data.db;

import com.macjim.saleskiosk.core.Hashing;
import com.macjim.saleskiosk.data.db.dao.SettingDao;
import com.macjim.saleskiosk.data.db.entity.SettingEntity;

import java.util.UUID;

/**
 * Default PIN / device settings. Used on first create and to repair installs that lost
 * hashes after a destructive schema upgrade.
 */
public final class PinSeed {

    private PinSeed() {
    }

    /** True when system PIN salt or hash is missing (unlock cannot succeed). */
    public static boolean needsDefaults(SettingDao settings) {
        if (settings == null) {
            return false;
        }
        String salt = settings.get(SettingKeys.SYSTEM_PIN_SALT);
        String hash = settings.get(SettingKeys.SYSTEM_PIN_HASH);
        String rounds = settings.get(SettingKeys.PIN_ITERATIONS);
        return empty(salt) || empty(hash) || empty(rounds);
    }

    /** Writes default system/master PINs and other seed keys when PIN hashes are missing. */
    public static void ensureDefaults(SettingDao settings) {
        if (settings == null || !needsDefaults(settings)) {
            return;
        }
        Hashing.PinHash system = Hashing.hashPin("1234");
        Hashing.PinHash master = Hashing.hashPin("9999");
        putIfMissing(settings, SettingKeys.DEVICE_ID, UUID.randomUUID().toString());
        settings.put(new SettingEntity(SettingKeys.SYSTEM_PIN_HASH, system.hashB64));
        settings.put(new SettingEntity(SettingKeys.SYSTEM_PIN_SALT, system.saltB64));
        settings.put(new SettingEntity(SettingKeys.MASTER_PIN_HASH, master.hashB64));
        settings.put(new SettingEntity(SettingKeys.MASTER_PIN_SALT, master.saltB64));
        settings.put(new SettingEntity(SettingKeys.PIN_ITERATIONS, Integer.toString(Hashing.ITERATIONS)));
        putIfMissing(settings, SettingKeys.DIM_AFTER_SEC, "60");
        putIfMissing(settings, SettingKeys.LOCK_AFTER_SEC, "300");
        putIfMissing(settings, SettingKeys.AUTH_REQUIRED, "false");
        putIfMissing(settings, SettingKeys.API_BASE_URL, "");
        putIfMissing(settings, SettingKeys.ITEMS_UPDATED_SINCE, "");
        putIfMissing(settings, SettingKeys.LAST_SUCCESS_POST_AT, "");
        putIfMissing(settings, SettingKeys.LAST_PULL_AT, "");
        putIfMissing(settings, SettingKeys.ARMED_PROMO, "");
        putIfMissing(settings, SettingKeys.SCANNER_DESCRIPTOR, "");
    }

    private static void putIfMissing(SettingDao settings, String key, String value) {
        String current = settings.get(key);
        if (empty(current)) {
            settings.put(new SettingEntity(key, value));
        }
    }

    private static boolean empty(String value) {
        return value == null || value.isEmpty();
    }
}
