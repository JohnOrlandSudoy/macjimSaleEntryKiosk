package com.macjim.saleskiosk.kiosk;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;

import com.macjim.saleskiosk.ui.settings.SettingsRules;

/**
 * Holds the device-admin component. {@link #applyPolicies()} is intentionally empty
 * until step 15 so development builds do not enter lock task or screen pinning.
 */
public final class KioskManager {

    private final Context appContext;
    private final ComponentName admin;
    private long maintenanceUntil;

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

    /** Five minutes. Does not start lock task; step 15 owns that. */
    public void beginMaintenance(long now) {
        maintenanceUntil = now + SettingsRules.MAINTENANCE_MS;
    }

    public boolean maintenanceActive(long now) {
        return SettingsRules.maintenanceActive(now, maintenanceUntil);
    }

    /** True when the window just ended. Policies are restored; lock task is not started. */
    public boolean finishIfExpired(long now) {
        if (maintenanceUntil != 0L && now >= maintenanceUntil) {
            maintenanceUntil = 0L;
            applyPolicies();
            return true;
        }
        return false;
    }

    public static boolean lockTaskOn(Activity activity) {
        if (activity == null) {
            return false;
        }
        ActivityManager manager = (ActivityManager) activity.getSystemService(Context.ACTIVITY_SERVICE);
        return manager != null && manager.getLockTaskModeState() != ActivityManager.LOCK_TASK_MODE_NONE;
    }

    public static void stopLockTask(Activity activity) {
        if (!lockTaskOn(activity)) {
            return;
        }
        try {
            activity.stopLockTask();
        } catch (IllegalArgumentException ignored) {
            // The activity was not the one that started lock task.
        }
    }

    @SuppressWarnings("deprecation")
    public boolean clearDeviceOwner() {
        DevicePolicyManager manager = (DevicePolicyManager)
                appContext.getSystemService(Context.DEVICE_POLICY_SERVICE);
        if (manager == null || !manager.isDeviceOwnerApp(appContext.getPackageName())) {
            return false;
        }
        manager.clearDeviceOwnerApp(appContext.getPackageName());
        return true;
    }
}
