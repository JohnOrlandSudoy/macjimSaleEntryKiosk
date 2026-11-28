package com.macjim.saleskiosk;

import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.WindowManager;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;

import com.google.android.material.snackbar.Snackbar;
import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.kiosk.IdleController;
import com.macjim.saleskiosk.ui.dsr.DsrFragment;
import com.macjim.saleskiosk.ui.home.HomeFragment;
import com.macjim.saleskiosk.ui.lock.LockFragment;

import java.time.LocalDate;

/**
 * Single activity. Starts locked. Back never finishes the activity.
 * Lock-task policies and startLockTask() stay off until step 15.
 */
public class KioskActivity extends AppCompatActivity implements IdleController.Callbacks {

    private boolean unlocked;
    private boolean unsavedEntry;
    private boolean pendingDiscardNotice;
    private IdleController idle;
    private LocalDate salesDate;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_kiosk);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (!unlocked || current() instanceof LockFragment || current() instanceof HomeFragment) {
                    return;
                }
                showHome();
            }
        });
        ServiceLocator.get().kiosk().applyPolicies();
        idle = IdleController.onMain(this);
        idle.start(chargingNow());
        loadIdleDurations();
        if (savedInstanceState == null) {
            showLock();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!unlocked && !(current() instanceof LockFragment)) {
            showLock();
        }
    }

    @Override
    protected void onDestroy() {
        if (idle != null) {
            idle.stop();
        }
        super.onDestroy();
    }

    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        if (idle != null) {
            idle.noteInteraction();
        }
    }

    public boolean isUnlocked() {
        return unlocked;
    }

    /** Later sheets call this while they hold input that idle lock will drop. */
    public void markUnsavedEntry() {
        unsavedEntry = true;
    }

    public void clearUnsavedEntry() {
        unsavedEntry = false;
    }

    public void unlock() {
        if (unlocked && current() instanceof HomeFragment) {
            return;
        }
        unlocked = true;
        salesDate = null;
        showHome();
        if (pendingDiscardNotice) {
            pendingDiscardNotice = false;
            Snackbar.make(findViewById(R.id.content), R.string.unsaved_discarded, Snackbar.LENGTH_LONG)
                    .show();
        }
    }

    public void lock() {
        unlocked = false;
        salesDate = null;
        showLock();
    }

    /** Null until the user picks a day. Unlock and lock both return to today. */
    public LocalDate salesDate() {
        if (salesDate == null) {
            return BusinessDates.todayManila(ServiceLocator.get().clock());
        }
        return salesDate;
    }

    public void setSalesDate(LocalDate date) {
        salesDate = date;
    }

    public void showDsr() {
        if (!unlocked) {
            showLock();
            return;
        }
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.content, new DsrFragment())
                .commit();
    }

    @Override
    public void setKeepScreenOn(boolean on) {
        if (on) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    @Override
    public void setDimmed(boolean dimmed) {
        WindowManager.LayoutParams params = getWindow().getAttributes();
        params.screenBrightness = dimmed
                ? IdleController.DIM_BRIGHTNESS
                : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        getWindow().setAttributes(params);
    }

    @Override
    public void onIdleLock() {
        if (!unlocked) {
            return;
        }
        pendingDiscardNotice = unsavedEntry;
        unsavedEntry = false;
        lock();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (current() instanceof LockFragment && swallow(event)) {
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private void loadIdleDurations() {
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            int dim = IdleController.DEFAULT_DIM_SEC;
            int lockAfter = IdleController.DEFAULT_LOCK_SEC;
            try {
                AppDatabase db = locator.database();
                dim = IdleController.seconds(
                        db.settingDao().get(SettingKeys.DIM_AFTER_SEC), IdleController.DEFAULT_DIM_SEC);
                lockAfter = IdleController.seconds(
                        db.settingDao().get(SettingKeys.LOCK_AFTER_SEC), IdleController.DEFAULT_LOCK_SEC);
            } catch (RuntimeException ignored) {
                dim = IdleController.DEFAULT_DIM_SEC;
                lockAfter = IdleController.DEFAULT_LOCK_SEC;
            }
            int dimSec = dim;
            int lockSec = lockAfter;
            locator.executors().main().execute(() -> {
                if (idle != null) {
                    idle.setDurations(dimSec, lockSec);
                }
            });
        });
    }

    private boolean chargingNow() {
        Intent battery = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (battery == null) {
            return false;
        }
        return battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
    }

    private void showLock() {
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.content, new LockFragment())
                .commit();
    }

    public void showHome() {
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.content, new HomeFragment())
                .commit();
    }

    private Fragment current() {
        return getSupportFragmentManager().findFragmentById(R.id.content);
    }

    private static boolean swallow(KeyEvent event) {
        int key = event.getKeyCode();
        return key != KeyEvent.KEYCODE_BACK
                && key != KeyEvent.KEYCODE_VOLUME_UP
                && key != KeyEvent.KEYCODE_VOLUME_DOWN
                && key != KeyEvent.KEYCODE_VOLUME_MUTE;
    }
}
