package com.macjim.saleskiosk.kiosk;

import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;

/**
 * Holds the device-admin component. {@link #applyPolicies()} is intentionally empty
 * until step 15 so development builds do not enter lock task or screen pinning.
 */
public final class KioskManager {

    private final Context appContext;
    private final ComponentName admin;

    public KioskManager(Context context) {
        this.appContext = context.getApplicationContext();
        this.admin = new ComponentName(appContext, KioskDeviceAdminReceiver.class);
    }

    public ComponentName admin() {
        return admin;
    }

    public boolean isDeviceOwner() {
        DevicePolicyManager manager = (DevicePolicyManager)
                appContext.getSystemService(Context.DEVICE_POLICY_SERVICE);
        return manager != null && manager.isDeviceOwnerApp(appContext.getPackageName());
    }

    public void applyPolicies() {
        // Step 15: setLockTaskPackages, lock-task features, status bar, keyguard,
        // persistent HOME, stay-on-while-plugged, and user restrictions.
    }
}
