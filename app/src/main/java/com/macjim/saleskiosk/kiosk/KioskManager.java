package com.macjim.saleskiosk.kiosk;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.UserManager;
import android.provider.Settings;

import com.macjim.saleskiosk.KioskActivity;
import com.macjim.saleskiosk.ui.settings.SettingsRules;

/** Device-owner policies. Without a device owner these calls are skipped. */
public final class KioskManager {

    public static final String SETTINGS_PACKAGE = "com.android.settings";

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

    private DevicePolicyManager manager() {
        return (DevicePolicyManager) appContext.getSystemService(Context.DEVICE_POLICY_SERVICE);
    }

    /** Allow-lists this app only, hides system UI, and makes it the persistent Home. */
    @SuppressWarnings("deprecation")
    public void applyPolicies() {
        DevicePolicyManager manager = manager();
        if (manager == null || !manager.isDeviceOwnerApp(appContext.getPackageName())) {
            return;
        }
        String pkg = appContext.getPackageName();
        safe(() -> manager.setLockTaskPackages(admin, new String[]{pkg}));
        safe(() -> manager.setLockTaskFeatures(admin, DevicePolicyManager.LOCK_TASK_FEATURE_NONE));
        safe(() -> manager.setStatusBarDisabled(admin, true));
        safe(() -> manager.setKeyguardDisabled(admin, true));
        IntentFilter home = new IntentFilter(Intent.ACTION_MAIN);
        home.addCategory(Intent.CATEGORY_HOME);
        home.addCategory(Intent.CATEGORY_DEFAULT);
        safe(() -> manager.addPersistentPreferredActivity(
                admin, home, new ComponentName(appContext, KioskActivity.class)));
        int plugged = BatteryManager.BATTERY_PLUGGED_AC
                | BatteryManager.BATTERY_PLUGGED_USB
                | BatteryManager.BATTERY_PLUGGED_WIRELESS;
        safe(() -> manager.setGlobalSetting(
                admin, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, String.valueOf(plugged)));
        safe(() -> manager.addUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT));
        safe(() -> manager.addUserRestriction(admin, UserManager.DISALLOW_ADD_USER));
        // DISALLOW_FACTORY_RESET is optional and is not applied. A release device owner
        // is cleared by a factory reset, so that restriction would block the documented exit.
    }

    /** Lets Bluetooth and Wi-Fi settings open while this app is the device owner. */
    public void allowSettings() {
        DevicePolicyManager manager = manager();
        if (manager == null || !manager.isDeviceOwnerApp(appContext.getPackageName())) {
            return;
        }
        safe(() -> manager.setLockTaskPackages(
                admin, new String[]{appContext.getPackageName(), SETTINGS_PACKAGE}));
    }

    private static void safe(Runnable action) {
        try {
            action.run();
        } catch (SecurityException ignored) {
            // One policy can fail on a given Android build. The others still apply.
        }
    }

    public boolean lockTaskPermitted() {
        DevicePolicyManager manager = manager();
        return manager != null && manager.isLockTaskPermitted(appContext.getPackageName());
    }

    /** Five minutes. The activity stops lock task and starts it again when this ends. */
    public void beginMaintenance(long now) {
        maintenanceUntil = now + SettingsRules.MAINTENANCE_MS;
        allowSettings();
    }

    public boolean maintenanceActive(long now) {
        return SettingsRules.maintenanceActive(now, maintenanceUntil);
    }

    /** True when the window just ended. Policies are restored. The activity starts lock task. */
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
