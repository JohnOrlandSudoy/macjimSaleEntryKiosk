package com.macjim.saleskiosk.data.api;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKeys;

/** Joy API access token and login time. Never log the token. */
public final class AccessTokenStore implements TokenStore {

    private static final String FILE = "kiosk_auth";
    private static final String ACCESS_TOKEN = "access_token";
    private static final String LOGIN_AT = "login_at";

    private final Context context;
    private SharedPreferences prefs;

    public AccessTokenStore(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override
    public synchronized String getToken() {
        try {
            String token = prefs().getString(ACCESS_TOKEN, "");
            return token == null ? "" : token;
        } catch (Exception e) {
            return "";
        }
    }

    @Override
    public synchronized void putToken(String token) {
        try {
            prefs().edit().putString(ACCESS_TOKEN, token == null ? "" : token).apply();
        } catch (Exception ignored) {
            // A phone that cannot open the keystore still runs offline.
        }
    }

    @Override
    public synchronized long getLoginAt() {
        try {
            return prefs().getLong(LOGIN_AT, 0L);
        } catch (Exception e) {
            return 0L;
        }
    }

    @Override
    public synchronized void putLoginAt(long millis) {
        try {
            prefs().edit().putLong(LOGIN_AT, millis).apply();
        } catch (Exception ignored) {
        }
    }

    @Override
    public synchronized void clear() {
        try {
            prefs().edit().remove(ACCESS_TOKEN).remove(LOGIN_AT).apply();
        } catch (Exception ignored) {
        }
    }

    private SharedPreferences prefs() throws Exception {
        if (prefs == null) {
            String masterKey = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC);
            prefs = EncryptedSharedPreferences.create(
                    FILE,
                    masterKey,
                    context,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM);
        }
        return prefs;
    }
}