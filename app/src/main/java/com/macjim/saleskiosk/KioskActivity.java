package com.macjim.saleskiosk;

import android.app.KeyguardManager;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;

import com.google.android.material.snackbar.Snackbar;
import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.core.Limits;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.data.db.entity.SettingEntity;
import com.macjim.saleskiosk.kiosk.IdleController;
import com.macjim.saleskiosk.kiosk.KioskManager;
import com.macjim.saleskiosk.kiosk.LockTaskGate;
import com.macjim.saleskiosk.scanner.ScanDelivery;
import com.macjim.saleskiosk.scanner.ScanRouter;
import com.macjim.saleskiosk.scanner.ScannerDeviceTracker;
import com.macjim.saleskiosk.ui.dsr.AddItemSheet;
import com.macjim.saleskiosk.ui.dsr.DsrFragment;
import com.macjim.saleskiosk.data.repo.DeviceSession;
import com.macjim.saleskiosk.ui.history.HistoryFragment;
import com.macjim.saleskiosk.ui.home.HomeFragment;
import com.macjim.saleskiosk.ui.recon.ReconFragment;
import com.macjim.saleskiosk.ui.report.ReportFragment;
import com.macjim.saleskiosk.ui.settings.SettingsFragment;
import com.macjim.saleskiosk.ui.settings.SettingsRules;
import com.macjim.saleskiosk.ui.settings.SyncStatusFragment;
import com.macjim.saleskiosk.ui.lock.LockFragment;

import java.time.LocalDate;

/**
 * Single activity. Starts locked. Back never finishes the activity.
 * Device owner enters lock task. Without it, startLockTask is screen pinning.
 */
public class KioskActivity extends AppCompatActivity implements IdleController.Callbacks {

    private boolean unlocked;
    private boolean unsavedEntry;
    private boolean pendingDiscardNotice;
    private IdleController idle;
    private LocalDate salesDate;
    private ScanRouter router;
    private ScannerDeviceTracker tracker;
    private ToneGenerator tones;
    private String scannerDescriptor = "";
    private String heldCode;
    private long heldUntil;
    private final Runnable settingsIdle = this::showHome;
    private final Runnable maintenanceDone = () -> {
        long now = System.currentTimeMillis();
        if (ServiceLocator.get().kiosk().finishIfExpired(now)) {
            auditMaintenance(now, "restored");
            maybeStartLockTask();
            if (current() instanceof SettingsFragment) {
                ((SettingsFragment) current()).onResume();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_kiosk);
        applyImmersive();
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
        tracker = new ScannerDeviceTracker();
        tracker.start(this);
        startTones();
        router = new ScanRouter(scanHost, new ScanRouter.MainScheduler(new Handler(Looper.getMainLooper())),
                SystemClock::elapsedRealtime);
        loadScannerDescriptor();
        if (savedInstanceState == null) {
            showLock();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        long now = System.currentTimeMillis();
        applyImmersive();
        if (ServiceLocator.get().kiosk().finishIfExpired(now)) {
            auditMaintenance(now, "restored");
        }
        maybeStartLockTask();
        if (unlocked) {
            refreshSalesDateOnUnlock();
        }
        if (!unlocked && !(current() instanceof LockFragment)) {
            showLock();
        }
    }

    @Override
    protected void onDestroy() {
        if (tracker != null) {
            tracker.stop();
        }
        if (tones != null) {
            tones.release();
            tones = null;
        }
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
        if (current() instanceof SettingsFragment) {
            bumpSettingsIdle();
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
        refreshSalesDateOnUnlock();
        showHome();
        if (pendingDiscardNotice) {
            pendingDiscardNotice = false;
            Snackbar.make(findViewById(R.id.content), R.string.unsaved_discarded, Snackbar.LENGTH_LONG)
                    .show();
        }
    }

    public void lock() {
        unlocked = false;
        heldCode = null;
        showLock();
    }

    public LiveData<ScannerDeviceTracker.ScannerState> scannerState() {
        return tracker.state();
    }

    /** A scan held because no promo was armed. Empty once it is used or older than 10 seconds. */
    public String takeHeldScan() {
        if (heldCode == null || !ScanDelivery.held(SystemClock.elapsedRealtime(), heldUntil)) {
            heldCode = null;
            return "";
        }
        String code = heldCode;
        heldCode = null;
        return code;
    }

    /** Persisted business date when valid; otherwise today in Manila. */
    public LocalDate salesDate() {
        if (salesDate != null) {
            return salesDate;
        }
        return BusinessDates.todayManila(ServiceLocator.get().clock());
    }

    public void setSalesDate(LocalDate date) {
        if (date == null) {
            return;
        }
        salesDate = date;
        persistSalesDate(date);
    }

    /** After unlock or resume: roll to today at Manila midnight; else restore saved date. */
    public void refreshSalesDateOnUnlock() {
        ServiceLocator locator = ServiceLocator.get();
        LocalDate today = BusinessDates.todayManila(locator.clock());
        locator.executors().diskIO().execute(() -> {
            LocalDate chosen = today;
            try {
                AppDatabase db = locator.database();
                String lastDay = db.settingDao().get(SettingKeys.SALES_DATE_DAY);
                if (lastDay != null && !lastDay.isEmpty()) {
                    LocalDate seen = LocalDate.parse(lastDay);
                    if (seen.isBefore(today)) {
                        chosen = today;
                        db.settingDao().put(new SettingEntity(SettingKeys.SALES_DATE, today.toString()));
                        db.settingDao().put(new SettingEntity(SettingKeys.SALES_DATE_DAY, today.toString()));
                    } else {
                        String saved = db.settingDao().get(SettingKeys.SALES_DATE);
                        if (saved != null && !saved.isEmpty()) {
                            LocalDate parsed = LocalDate.parse(saved);
                            if (Limits.dateEditable(parsed, today)) {
                                chosen = parsed;
                            }
                        }
                    }
                } else {
                    db.settingDao().put(new SettingEntity(SettingKeys.SALES_DATE_DAY, today.toString()));
                }
            } catch (RuntimeException ignored) {
                chosen = today;
            }
            LocalDate ready = chosen;
            locator.executors().main().execute(() -> salesDate = ready);
        });
    }

    private void persistSalesDate(LocalDate date) {
        ServiceLocator locator = ServiceLocator.get();
        LocalDate today = BusinessDates.todayManila(locator.clock());
        String iso = date.toString();
        locator.executors().diskIO().execute(() -> {
            try {
                AppDatabase db = locator.database();
                db.settingDao().put(new SettingEntity(SettingKeys.SALES_DATE, iso));
                db.settingDao().put(new SettingEntity(SettingKeys.SALES_DATE_DAY, today.toString()));
            } catch (RuntimeException ignored) {
                // In-memory date still applies for this session.
            }
        });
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

    public void showHistory() {
        if (!unlocked) {
            showLock();
            return;
        }
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.content, new HistoryFragment())
                .commit();
    }

    public void showReport() {
        if (!unlocked) {
            showLock();
            return;
        }
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.content, new ReportFragment())
                .commit();
    }

    public void showSettings() {
        if (!unlocked) {
            showLock();
            return;
        }
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.content, new SettingsFragment())
                .commit();
    }

    public void reloadIdle() {
        loadIdleDurations();
    }

    public void beginMaintenance() {
        long now = System.currentTimeMillis();
        ServiceLocator.get().kiosk().beginMaintenance(now);
        KioskManager.stopLockTask(this);
        auditMaintenance(now, "maintenance");
        getWindow().getDecorView().removeCallbacks(maintenanceDone);
        getWindow().getDecorView().postDelayed(maintenanceDone, SettingsRules.MAINTENANCE_MS);
    }

    public boolean maintenanceOn() {
        return ServiceLocator.get().kiosk().maintenanceActive(System.currentTimeMillis());
    }

    public void bumpSettingsIdle() {
        View root = getWindow().getDecorView();
        root.removeCallbacks(settingsIdle);
        root.postDelayed(settingsIdle, SettingsRules.IDLE_EXIT_MS);
    }

    public void clearSettingsIdle() {
        getWindow().getDecorView().removeCallbacks(settingsIdle);
    }

    public ScanRouter.Timing lastScanTiming() {
        return router == null ? null : router.lastTiming();
    }

    public void showSync() {
        if (!unlocked) {
            showLock();
            return;
        }
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.content, new SyncStatusFragment())
                .commit();
    }

    public void showRecon() {
        if (!unlocked) {
            showLock();
            return;
        }
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.content, new ReconFragment())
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
        if (router != null && router.onKey(event)) {
            return true;
        }
        if (current() instanceof LockFragment && swallow(event)) {
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            applyImmersive();
        }
    }

    private void applyImmersive() {
        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(
                getWindow(), getWindow().getDecorView());
        controller.hide(WindowInsetsCompat.Type.systemBars());
        controller.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
    }

    /** Full lock task when this package is allow-listed. Otherwise Android offers screen pinning. */
    private void maybeStartLockTask() {
        KeyguardManager keyguard = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        boolean showing = keyguard != null && keyguard.isKeyguardLocked();
        KioskManager kiosk = ServiceLocator.get().kiosk();
        boolean start = LockTaskGate.shouldStart(
                kiosk.maintenanceActive(System.currentTimeMillis()),
                KioskManager.lockTaskOn(this),
                showing);
        if (!start) {
            return;
        }
        try {
            startLockTask();
        } catch (IllegalArgumentException | IllegalStateException ignored) {
            // The activity is not in front, or this device rejected lock task.
        }
    }

    private void auditMaintenance(long now, String detail) {
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            try {
                DeviceSession.audit(locator.database(), now, "KIOSK_EXIT", detail);
            } catch (RuntimeException ignored) {
                // The window still ends if the audit row cannot be written.
            }
        });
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

    private final ScanRouter.Host scanHost = new ScanRouter.Host() {
        @Override
        public String savedDescriptor() {
            return scannerDescriptor;
        }

        @Override
        public void rememberDescriptor(String descriptor) {
            scannerDescriptor = descriptor == null ? "" : descriptor;
            if (tracker != null) {
                tracker.setDescriptor(scannerDescriptor);
            }
            ServiceLocator locator = ServiceLocator.get();
            locator.executors().diskIO().execute(() -> {
                try {
                    locator.database().settingDao().put(
                            new SettingEntity(SettingKeys.SCANNER_DESCRIPTOR, scannerDescriptor));
                } catch (RuntimeException ignored) {
                    // The dot still follows the in-memory descriptor for this run.
                }
            });
        }

        @Override
        public boolean textFieldFocused() {
            View focus = getCurrentFocus();
            return focus instanceof EditText && focus.isFocused();
        }

        @Override
        public void insertText(String text) {
            View focus = getCurrentFocus();
            if (!(focus instanceof EditText) || text == null || text.isEmpty()) {
                return;
            }
            EditText edit = (EditText) focus;
            int start = Math.max(edit.getSelectionStart(), 0);
            int end = Math.max(edit.getSelectionEnd(), start);
            edit.getText().replace(start, end, text);
        }

        @Override
        public void onScan(String code) {
            deliverScan(code);
        }
    };

    private void deliverScan(String code) {
        if (idle != null) {
            idle.noteScan();
        }
        Fragment screen = current();
        if (screen instanceof SettingsFragment) {
            boolean busy = false;
            for (Fragment child : screen.getChildFragmentManager().getFragments()) {
                if (child != null && child.isVisible()) {
                    busy = true;
                }
            }
            if (busy) {
                beep(false);
                snack(R.string.scan_ignored);
                return;
            }
            beep(true);
            ((SettingsFragment) screen).showScan(code);
            return;
        }
        ScanDelivery.Place place = scanPlace();
        if (place == ScanDelivery.Place.ADD) {
            beep(true);
            if (screen == null) {
                return;
            }
            Fragment sheet = screen.getChildFragmentManager().findFragmentByTag("add-item");
            if (sheet instanceof AddItemSheet) {
                ((AddItemSheet) sheet).onScan(code);
                return;
            }
            Fragment photo = screen.getChildFragmentManager().findFragmentByTag("dsr-photo-review");
            if (photo instanceof com.macjim.saleskiosk.ui.dsr.DsrPhotoReviewSheet) {
                ((com.macjim.saleskiosk.ui.dsr.DsrPhotoReviewSheet) photo).onScan(code);
            }
            return;
        }
        if (place == ScanDelivery.Place.DSR) {
            readArmedPromo(code);
            return;
        }
        ScanDelivery.Action action = ScanDelivery.choose(place, true, false);
        beep(false);
        if (action != ScanDelivery.Action.SWALLOW) {
            snack(R.string.scan_ignored);
        }
    }

    private void readArmedPromo(String code) {
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            String armed = "";
            try {
                String value = locator.database().settingDao().get(SettingKeys.ARMED_PROMO);
                armed = value == null ? "" : value;
            } catch (RuntimeException ignored) {
                armed = "";
            }
            String promo = armed;
            locator.executors().main().execute(() -> openArmedScan(code, promo));
        });
    }

    private void openArmedScan(String code, String promo) {
        if (scanPlace() != ScanDelivery.Place.DSR) {
            return;
        }
        boolean armed = promo != null && !promo.isEmpty();
        ScanDelivery.Action action = ScanDelivery.choose(ScanDelivery.Place.DSR, true, armed);
        beep(true);
        if (action == ScanDelivery.Action.HOLD) {
            heldCode = code;
            heldUntil = SystemClock.elapsedRealtime() + ScanDelivery.HOLD_MS;
            snack(R.string.scan_arm_first);
            return;
        }
        heldCode = null;
        Fragment screen = current();
        if (screen instanceof DsrFragment) {
            ((DsrFragment) screen).openScanned(promo, code);
        }
    }

    private ScanDelivery.Place scanPlace() {
        if (!unlocked || current() instanceof LockFragment) {
            return ScanDelivery.Place.LOCK;
        }
        Fragment screen = current();
        if (screen instanceof ReconFragment) {
            return ScanDelivery.Place.OTHER;
        }
        if (!(screen instanceof DsrFragment)) {
            return ScanDelivery.Place.OTHER;
        }
        if (screen.getChildFragmentManager().findFragmentByTag("master-pin") != null) {
            return ScanDelivery.Place.MASTER;
        }
        if (screen.getChildFragmentManager().findFragmentByTag("edit-line") != null) {
            return ScanDelivery.Place.NUMERIC;
        }
        if (screen.getChildFragmentManager().findFragmentByTag("add-item") != null
                || screen.getChildFragmentManager().findFragmentByTag("dsr-photo-review") != null) {
            return ScanDelivery.Place.ADD;
        }
        if (screen.getChildFragmentManager().findFragmentByTag("date") != null
                || screen.getChildFragmentManager().findFragmentByTag("store") != null
                || screen.getChildFragmentManager().findFragmentByTag("promo-edit") != null
                || screen.getChildFragmentManager().findFragmentByTag("close-promo") != null
                || screen.getChildFragmentManager().findFragmentByTag("day-off") != null) {
            return ScanDelivery.Place.OTHER;
        }
        return ScanDelivery.Place.DSR;
    }

    private void loadScannerDescriptor() {
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            String saved = "";
            try {
                String value = locator.database().settingDao().get(SettingKeys.SCANNER_DESCRIPTOR);
                saved = value == null ? "" : value;
            } catch (RuntimeException ignored) {
                saved = "";
            }
            String ready = saved;
            locator.executors().main().execute(() -> {
                if (!scannerDescriptor.isEmpty()) {
                    return;
                }
                scannerDescriptor = ready;
                if (tracker != null) {
                    tracker.setDescriptor(ready);
                }
            });
        });
    }

    private void startTones() {
        try {
            tones = new ToneGenerator(AudioManager.STREAM_MUSIC, 80);
        } catch (RuntimeException ignored) {
            tones = null;
        }
    }

    private void beep(boolean accepted) {
        if (tones == null) {
            return;
        }
        try {
            tones.startTone(accepted ? ToneGenerator.TONE_PROP_ACK : ToneGenerator.TONE_PROP_NACK,
                    accepted ? 90 : 180);
        } catch (RuntimeException ignored) {
            // A missing tone must not drop the scan.
        }
    }

    private void snack(int message) {
        View content = findViewById(R.id.content);
        if (content != null) {
            Snackbar.make(content, message, Snackbar.LENGTH_LONG).show();
        }
    }

    private static boolean swallow(KeyEvent event) {
        int key = event.getKeyCode();
        return key != KeyEvent.KEYCODE_BACK
                && key != KeyEvent.KEYCODE_VOLUME_UP
                && key != KeyEvent.KEYCODE_VOLUME_DOWN
                && key != KeyEvent.KEYCODE_VOLUME_MUTE;
    }
}
