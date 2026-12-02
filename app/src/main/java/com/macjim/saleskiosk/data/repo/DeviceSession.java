package com.macjim.saleskiosk.data.repo;

import android.os.Build;

import com.macjim.saleskiosk.BuildConfig;
import com.macjim.saleskiosk.core.Hashing;
import com.macjim.saleskiosk.data.api.ApiClient;
import com.macjim.saleskiosk.data.api.DeviceTokenStore;
import com.macjim.saleskiosk.data.api.KioskApi;
import com.macjim.saleskiosk.data.api.dto.ApiErrorResponse;
import com.macjim.saleskiosk.data.api.dto.HealthResponse;
import com.macjim.saleskiosk.data.api.dto.RegisterRequest;
import com.macjim.saleskiosk.data.api.dto.RegisterResponse;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.data.db.entity.AuditLogEntity;
import com.macjim.saleskiosk.data.db.entity.SettingEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;
import com.macjim.saleskiosk.ui.settings.SettingsRules;

import java.io.IOException;

import retrofit2.Response;

/** Register, rotate, paste, and PIN changes. Tokens and PINs are never written to the audit log. */
public final class DeviceSession {

    public static final class Outcome {
        public final boolean ok;
        public final String message;

        public Outcome(boolean ok, String message) {
            this.ok = ok;
            this.message = message == null ? "" : message;
        }
    }

    public static final class HealthHit {
        public final boolean ok;
        public final String serverTime;
        public final long latencyMs;
        public final String message;

        public HealthHit(boolean ok, String serverTime, long latencyMs, String message) {
            this.ok = ok;
            this.serverTime = serverTime == null ? "" : serverTime;
            this.latencyMs = latencyMs;
            this.message = message == null ? "" : message;
        }
    }

    private DeviceSession() {
    }

    public static Outcome register(AppDatabase db, KioskApi api, DeviceTokenStore tokens, String pairing) {
        if (!SettingsRules.pairingCode(pairing)) {
            return new Outcome(false, "digits");
        }
        StoreConfigEntity store = db.configDao().getStore();
        RegisterRequest body = new RegisterRequest();
        body.pairingCode = pairing;
        body.storeCode = store == null || store.storeCode.isEmpty() ? "SJDM" : store.storeCode;
        String device = db.settingDao().get(SettingKeys.DEVICE_ID);
        body.deviceId = device == null ? "" : device;
        body.deviceModel = Build.MODEL == null ? "" : Build.MODEL;
        body.androidVersion = Build.VERSION.RELEASE == null ? "" : Build.VERSION.RELEASE;
        body.appVersion = BuildConfig.VERSION_NAME;
        try {
            Response<RegisterResponse> response = api.register(body).execute();
            if (response.isSuccessful() && response.body() != null && tokenOf(response.body()) != null) {
                saveToken(db, tokens, response.body(), store);
                return new Outcome(true, "registered");
            }
            return new Outcome(false, errorMessage(response));
        } catch (IOException e) {
            return new Outcome(false, "offline");
        }
    }

    public static Outcome rotate(AppDatabase db, KioskApi api, DeviceTokenStore tokens) {
        String current = tokens.get();
        if (current == null || current.isEmpty()) {
            return new Outcome(false, "missing");
        }
        try {
            Response<RegisterResponse> response = api.rotateToken().execute();
            if (response.isSuccessful() && response.body() != null && tokenOf(response.body()) != null) {
                StoreConfigEntity store = db.configDao().getStore();
                saveToken(db, tokens, response.body(), store);
                return new Outcome(true, "rotated");
            }
            if (response.code() == 401) {
                db.settingDao().put(new SettingEntity(SettingKeys.AUTH_REQUIRED, "true"));
            }
            return new Outcome(false, errorMessage(response));
        } catch (IOException e) {
            return new Outcome(false, "offline");
        }
    }

    public static Outcome paste(AppDatabase db, DeviceTokenStore tokens, String raw) {
        String token = SettingsRules.pastedToken(raw);
        if (token == null) {
            return new Outcome(false, "empty");
        }
        tokens.put(token);
        db.settingDao().put(new SettingEntity(SettingKeys.AUTH_REQUIRED, "false"));
        return new Outcome(true, "pasted");
    }

    public static HealthHit health(KioskApi api) {
        long started = System.nanoTime();
        try {
            Response<HealthResponse> response = api.health().execute();
            long latency = (System.nanoTime() - started) / 1_000_000L;
            if (response.isSuccessful() && response.body() != null && "ok".equals(response.body().status)) {
                return new HealthHit(true, response.body().serverTime, latency, "");
            }
            return new HealthHit(false, "", latency, errorMessage(response));
        } catch (IOException e) {
            long latency = (System.nanoTime() - started) / 1_000_000L;
            return new HealthHit(false, "", latency, "offline");
        }
    }

    public static Outcome saveUrl(AppDatabase db, String raw, boolean live) {
        String url = SettingsRules.baseUrl(raw, live);
        if (url == null) {
            return new Outcome(false, "https");
        }
        db.settingDao().put(new SettingEntity(SettingKeys.API_BASE_URL, url));
        return new Outcome(true, url);
    }

    /** Null when the PIN was changed. The digits are not audited. */
    public static String changePin(AppDatabase db, boolean system, String oldPin, String next, String confirm,
                                   long now) {
        String problem = SettingsRules.pinProblem(oldPin, next, confirm);
        if (problem != null) {
            return problem;
        }
        String saltKey = system ? SettingKeys.SYSTEM_PIN_SALT : SettingKeys.MASTER_PIN_SALT;
        String hashKey = system ? SettingKeys.SYSTEM_PIN_HASH : SettingKeys.MASTER_PIN_HASH;
        String otherSaltKey = system ? SettingKeys.MASTER_PIN_SALT : SettingKeys.SYSTEM_PIN_SALT;
        String otherHashKey = system ? SettingKeys.MASTER_PIN_HASH : SettingKeys.SYSTEM_PIN_HASH;
        String rounds = db.settingDao().get(SettingKeys.PIN_ITERATIONS);
        String salt = db.settingDao().get(saltKey);
        String hash = db.settingDao().get(hashKey);
        String otherSalt = db.settingDao().get(otherSaltKey);
        String otherHash = db.settingDao().get(otherHashKey);
        if (rounds == null || salt == null || hash == null || otherSalt == null || otherHash == null) {
            return "storage";
        }
        int iterations = Integer.parseInt(rounds);
        if (!Hashing.verify(oldPin, salt, hash, iterations)) {
            audit(db, now, "PIN_FAIL", system ? "system" : "master");
            return "wrong";
        }
        if (Hashing.verify(next, otherSalt, otherHash, iterations)) {
            return "same";
        }
        Hashing.PinHash created = Hashing.hashPin(next);
        db.settingDao().put(new SettingEntity(saltKey, created.saltB64));
        db.settingDao().put(new SettingEntity(hashKey, created.hashB64));
        db.settingDao().put(new SettingEntity(SettingKeys.PIN_ITERATIONS, Integer.toString(created.iterations)));
        audit(db, now, "PIN_OK", system ? "system" : "master");
        return null;
    }

    public static void audit(AppDatabase db, long now, String type, String detail) {
        AuditLogEntity entry = new AuditLogEntity();
        entry.at = now;
        entry.type = type;
        entry.detail = detail;
        db.auditDao().insert(entry);
    }

    private static void saveToken(AppDatabase db, DeviceTokenStore tokens, RegisterResponse body,
                                  StoreConfigEntity store) {
        tokens.put(body.deviceToken);
        db.settingDao().put(new SettingEntity(SettingKeys.AUTH_REQUIRED, "false"));
        if (body.storeCode == null || body.storeCode.isEmpty()) {
            return;
        }
        StoreConfigEntity row = store == null ? new StoreConfigEntity() : store;
        if (!body.storeCode.equals(row.storeCode)) {
            row.storeCode = body.storeCode;
            db.configDao().upsertStore(row);
        }
    }

    private static String tokenOf(RegisterResponse body) {
        if (body.deviceToken == null || body.deviceToken.trim().isEmpty()) {
            return null;
        }
        return body.deviceToken;
    }

    private static String errorMessage(Response<?> response) {
        try {
            String raw = response.errorBody() == null ? "" : response.errorBody().string();
            ApiErrorResponse error = raw.isEmpty() ? null : ApiClient.gson().fromJson(raw, ApiErrorResponse.class);
            if (error != null && error.error != null && error.error.message != null && !error.error.message.isEmpty()) {
                return error.error.message;
            }
        } catch (IOException | RuntimeException ignored) {
            return "http";
        }
        return "http";
    }
}
