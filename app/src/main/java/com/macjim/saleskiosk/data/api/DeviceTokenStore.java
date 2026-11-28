package com.macjim.saleskiosk.data.api;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKeys;

/** Device token only. Never log the value. */
public final class DeviceTokenStore {

    private static final String FILE = "kiosk_device";
    private static final String TOKEN = "device_token";

    private final Context context;
    private SharedPreferences prefs;

    public DeviceTokenStore(Context context) {
        this.context = context.getApplicationContext();
    }

    public synchronized String get() {
        try {
            return prefs().getString(TOKEN, "");
        } catch (Exception e) {
            return "";
        }
    }

    public synchronized void put(String token) {
        try {
            prefs().edit().putString(TOKEN, token == null ? "" : token).apply();
        } catch (Exception ignored) {
            // A phone that cannot open the keystore still runs offline.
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
