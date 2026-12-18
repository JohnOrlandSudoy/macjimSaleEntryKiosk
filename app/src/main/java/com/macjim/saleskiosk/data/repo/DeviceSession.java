package com.macjim.saleskiosk.data.repo;

import android.content.Context;

import com.macjim.saleskiosk.core.Hashing;
import com.macjim.saleskiosk.data.api.ApiClient;
import com.macjim.saleskiosk.data.api.AuthInterceptor;
import com.macjim.saleskiosk.data.api.JoyErrorParser;
import com.macjim.saleskiosk.data.api.TokenStore;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.data.db.entity.AuditLogEntity;
import com.macjim.saleskiosk.data.db.entity.SettingEntity;
import com.macjim.saleskiosk.ui.settings.SettingsRules;

import java.io.IOException;

/** PIN changes, API URL, and Joy test login. Credentials and tokens are never audited. */
public final class DeviceSession {

    public static final class Outcome {
        public final boolean ok;
        public final String message;

        public Outcome(boolean ok, String message) {
            this.ok = ok;
            this.message = message == null ? "" : message;
        }
    }

    public static final class LoginHit {
        public final boolean ok;
        public final long latencyMs;
        public final String message;

        public LoginHit(boolean ok, long latencyMs, String message) {
            this.ok = ok;
            this.latencyMs = latencyMs;
            this.message = message == null ? "" : message;
        }
    }

    private DeviceSession() {
    }

    public static Outcome saveUrl(AppDatabase db, String raw, boolean live) {
        String url = SettingsRules.baseUrl(raw, live);
        if (url == null) {
            return new Outcome(false, "https");
        }
        db.settingDao().put(new SettingEntity(SettingKeys.API_BASE_URL, url));
        return new Outcome(true, url);
    }

    /** Calls Joy login-user and caches the access token. Never logs secrets. */
    public static LoginHit testLogin(Context context, AppDatabase db, TokenStore tokens) {
        String base = "";
        try {
            String stored = db.settingDao().get(SettingKeys.API_BASE_URL);
            if (stored != null) {
                base = stored;
            }
        } catch (RuntimeException ignored) {
            base = "";
        }
        long started = System.nanoTime();
        try {
            AuthInterceptor auth = ApiClient.authFor(context, tokens, base);
            String token = auth.loginBlocking();
            long latency = (System.nanoTime() - started) / 1_000_000L;
            if (token == null || token.isEmpty()) {
                return new LoginHit(false, latency, "Login failed");
            }
            db.settingDao().put(new SettingEntity(SettingKeys.AUTH_REQUIRED, "false"));
            return new LoginHit(true, latency, "OK");
        } catch (IOException e) {
            long latency = (System.nanoTime() - started) / 1_000_000L;
            return new LoginHit(false, latency, "offline");
        } catch (RuntimeException e) {
            long latency = (System.nanoTime() - started) / 1_000_000L;
            return new LoginHit(false, latency, "Login failed");
        }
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

    /** Prefer JoyErrorParser for display; kept for any leftover call sites. */
    public static String joyMessage(String rawJson) {
        return JoyErrorParser.message(rawJson);
    }
}
