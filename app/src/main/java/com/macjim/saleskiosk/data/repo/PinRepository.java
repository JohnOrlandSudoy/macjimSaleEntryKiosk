package com.macjim.saleskiosk.data.repo;

import com.macjim.saleskiosk.core.AppClock;
import com.macjim.saleskiosk.core.Hashing;
import com.macjim.saleskiosk.core.Result;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.data.db.dao.AuditDao;
import com.macjim.saleskiosk.data.db.dao.SettingDao;
import com.macjim.saleskiosk.data.db.entity.AuditLogEntity;

import java.util.concurrent.Executor;

/**
 * Checks the system and master PINs against the stored hashes.
 * The PIN is never written to the audit log. Callers get the result on {@code main}.
 */
public class PinRepository {

    public static final String PIN_OK = "PIN_OK";
    public static final String PIN_FAIL = "PIN_FAIL";
    public static final String MASTER_OK = "MASTER_OK";
    public static final String STORAGE = "storage";

    public interface Callback {
        void onResult(Result<Boolean> result);
    }

    private final SettingDao settings;
    private final AuditDao audit;
    private final AppClock clock;
    private final Executor diskIO;
    private final Executor main;

    public PinRepository(SettingDao settings, AuditDao audit, AppClock clock,
                         Executor diskIO, Executor main) {
        this.settings = settings;
        this.audit = audit;
        this.clock = clock;
        this.diskIO = diskIO;
        this.main = main;
    }

    /** Used when Room cannot be opened. The lock screen still shows. */
    public static PinRepository unavailable(AppClock clock, Executor diskIO, Executor main) {
        return new PinRepository(null, null, clock, diskIO, main);
    }

    public void probe(Callback callback) {
        diskIO.execute(() -> deliver(callback, storageProbe()));
    }

    public void verifySystem(String pin, Callback callback) {
        diskIO.execute(() -> deliver(callback, check(pin, SettingKeys.SYSTEM_PIN_SALT,
                SettingKeys.SYSTEM_PIN_HASH, PIN_OK, "system")));
    }

    public void verifyMaster(String pin, Callback callback) {
        diskIO.execute(() -> deliver(callback, check(pin, SettingKeys.MASTER_PIN_SALT,
                SettingKeys.MASTER_PIN_HASH, MASTER_OK, "master")));
    }

    private void deliver(Callback callback, Result<Boolean> result) {
        main.execute(() -> callback.onResult(result));
    }

    private Result<Boolean> storageProbe() {
        if (settings == null) {
            return Result.fail(STORAGE);
        }
        try {
            String hash = settings.get(SettingKeys.SYSTEM_PIN_HASH);
            if (hash == null || hash.isEmpty()) {
                return Result.fail(STORAGE);
            }
            return Result.ok(true);
        } catch (RuntimeException e) {
            return Result.fail(STORAGE);
        }
    }

    private Result<Boolean> check(String pin, String saltKey, String hashKey, String okType, String detail) {
        if (settings == null || audit == null) {
            return Result.fail(STORAGE);
        }
        try {
            if (pin == null || !pin.matches("[0-9]{4}")) {
                audit(PIN_FAIL, detail);
                return Result.ok(false);
            }
            String salt = settings.get(saltKey);
            String hash = settings.get(hashKey);
            String rounds = settings.get(SettingKeys.PIN_ITERATIONS);
            if (salt == null || hash == null || rounds == null
                    || salt.isEmpty() || hash.isEmpty() || rounds.isEmpty()) {
                return Result.fail(STORAGE);
            }
            boolean ok = Hashing.verify(pin, salt, hash, Integer.parseInt(rounds));
            audit(ok ? okType : PIN_FAIL, detail);
            return Result.ok(ok);
        } catch (RuntimeException e) {
            return Result.fail(STORAGE);
        }
    }

    private void audit(String type, String detail) {
        AuditLogEntity entry = new AuditLogEntity();
        entry.at = clock.nowManila().toInstant().toEpochMilli();
        entry.type = type;
        entry.detail = detail;
        audit.insert(entry);
    }
}
