package com.macjim.saleskiosk.ui.settings;

import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.snackbar.Snackbar;
import com.macjim.saleskiosk.BuildConfig;
import com.macjim.saleskiosk.KioskActivity;
import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.core.Result;
import com.macjim.saleskiosk.data.api.MockToggles;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;
import com.macjim.saleskiosk.data.repo.DeviceSession;
import com.macjim.saleskiosk.data.repo.PromoRepository;
import com.macjim.saleskiosk.kiosk.IdleController;
import com.macjim.saleskiosk.kiosk.KioskManager;
import com.macjim.saleskiosk.kiosk.LockTaskGate;
import com.macjim.saleskiosk.scanner.ScanRouter;
import com.macjim.saleskiosk.scanner.ScannerDot;
import com.macjim.saleskiosk.sync.SyncScheduler;

import java.io.File;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Every settings section. Home asks for the master PIN before this screen opens. */
public class SettingsFragment extends Fragment {

    private static final DateTimeFormatter CLOCK =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.of("Asia/Manila"));

    private TextView offline;
    private TextView pinHint;
    private TextView pinning;
    private TextView storeBody;
    private TextView url;
    private TextView health;
    private TextView managed;
    private TextView scannerBody;
    private TextView scanResult;
    private TextView syncBody;
    private TextView promoSyncBody;
    private TextView kioskBody;
    private TextView aboutBody;
    private View storeEdit;
    private View systemPin;
    private View masterPin;
    private View bluetooth;
    private View wifi;
    private View removeOwner;
    private LinearLayout promos;
    private Snapshot snapshot = new Snapshot();
    private String scanLine = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_settings, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        offline = view.findViewById(R.id.offline_label);
        pinHint = view.findViewById(R.id.settings_pin_hint);
        pinning = view.findViewById(R.id.settings_pinning);
        storeBody = view.findViewById(R.id.settings_store_body);
        url = view.findViewById(R.id.settings_url);
        health = view.findViewById(R.id.settings_health);
        managed = view.findViewById(R.id.settings_managed);
        scannerBody = view.findViewById(R.id.settings_scanner_body);
        scanResult = view.findViewById(R.id.settings_scan_result);
        syncBody = view.findViewById(R.id.settings_sync_body);
        promoSyncBody = view.findViewById(R.id.settings_promo_sync_body);
        kioskBody = view.findViewById(R.id.settings_kiosk_body);
        aboutBody = view.findViewById(R.id.settings_about_body);
        storeEdit = view.findViewById(R.id.settings_store_edit);
        systemPin = view.findViewById(R.id.settings_system_pin);
        masterPin = view.findViewById(R.id.settings_master_pin);
        bluetooth = view.findViewById(R.id.settings_bluetooth);
        wifi = view.findViewById(R.id.settings_wifi);
        removeOwner = view.findViewById(R.id.settings_remove_owner);
        promos = view.findViewById(R.id.settings_promos);
        storeEdit.setOnClickListener(v -> openStore());
        view.findViewById(R.id.settings_promo_add).setOnClickListener(v ->
                open("promo-manual", PromoManualSheet.create()));
        view.findViewById(R.id.settings_sync_promos).setOnClickListener(v -> syncPromos());
        view.findViewById(R.id.settings_url_edit).setOnClickListener(v -> open("api-url", ApiSettingsSheet.url()));
        view.findViewById(R.id.settings_test).setOnClickListener(v -> testLogin());
        systemPin.setOnClickListener(v -> open("pin", ChangePinSheet.create(true)));
        masterPin.setOnClickListener(v -> open("pin", ChangePinSheet.create(false)));
        view.findViewById(R.id.settings_sync_now).setOnClickListener(v -> {
            SyncScheduler.enqueue(requireContext());
            snack(R.string.sync_now);
        });
        view.findViewById(R.id.settings_maintenance).setOnClickListener(v -> {
            if (getActivity() instanceof KioskActivity) {
                ((KioskActivity) getActivity()).beginMaintenance();
                snack(R.string.settings_maintenance_on);
                paintKiosk();
            }
        });
        bluetooth.setOnClickListener(v -> openBluetoothSettings());
        wifi.setOnClickListener(v -> openSystem(Settings.ACTION_WIFI_SETTINGS));
        removeOwner.setOnClickListener(v -> removeOwner());
        view.findViewById(R.id.settings_idle).setOnClickListener(v ->
                open("idle", MaintenanceSheet.create(snapshot.dimSec, snapshot.lockSec)));
        view.findViewById(R.id.settings_back).setOnClickListener(v -> {
            if (getActivity() instanceof KioskActivity) {
                ((KioskActivity) getActivity()).showHome();
            }
        });
        view.findViewById(R.id.settings_close).setOnClickListener(v -> {
            if (getActivity() instanceof KioskActivity) {
                ((KioskActivity) getActivity()).showHome();
            }
        });
        if (getActivity() instanceof KioskActivity) {
            ScannerDot.watch(view.findViewById(R.id.scanner_dot),
                    ((KioskActivity) getActivity()).scannerState(), getViewLifecycleOwner());
            ((KioskActivity) getActivity()).scannerState().observe(getViewLifecycleOwner(), state -> paintScanner(state));
        }
        View mock = view.findViewById(R.id.settings_mock);
        if (MockToggles.available()) {
            mock.setVisibility(View.VISIBLE);
            wireMock(view.findViewById(R.id.mock_offline), MockToggles::offline);
            wireMock(view.findViewById(R.id.mock_500), MockToggles::serverError);
            wireMock(view.findViewById(R.id.mock_401), MockToggles::unauthorized);
            wireMock(view.findViewById(R.id.mock_delay), MockToggles::delay);
            view.findViewById(R.id.mock_reset).setOnClickListener(v -> {
                MockToggles.reset();
                ((CheckBox) view.findViewById(R.id.mock_offline)).setChecked(false);
                ((CheckBox) view.findViewById(R.id.mock_500)).setChecked(false);
                ((CheckBox) view.findViewById(R.id.mock_401)).setChecked(false);
                ((CheckBox) view.findViewById(R.id.mock_delay)).setChecked(false);
            });
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!(getActivity() instanceof KioskActivity) || !((KioskActivity) getActivity()).isUnlocked()) {
            if (getActivity() instanceof KioskActivity) {
                ((KioskActivity) getActivity()).lock();
            }
            return;
        }
        ((KioskActivity) getActivity()).bumpSettingsIdle();
        offline.setVisibility(online() ? View.GONE : View.VISIBLE);
        load();
    }

    @Override
    public void onPause() {
        if (getActivity() instanceof KioskActivity) {
            ((KioskActivity) getActivity()).clearSettingsIdle();
        }
        super.onPause();
    }

    public void showScan(String code) {
        if (!(getActivity() instanceof KioskActivity) || !isAdded()) {
            return;
        }
        ((KioskActivity) getActivity()).bumpSettingsIdle();
        ScanRouter.Timing timing = ((KioskActivity) getActivity()).lastScanTiming();
        String when = CLOCK.format(ServiceLocator.get().clock().nowManila());
        long avg = timing == null ? 0L : timing.avgGapMs;
        long max = timing == null ? 0L : timing.maxGapMs;
        scanLine = code + " · avg " + avg + " ms · max " + max + " ms · " + when;
        scanResult.setText(getString(R.string.settings_test_scan) + "\n" + scanLine);
    }

    private void load() {
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            Snapshot ready = new Snapshot();
            try {
                ready = read(locator);
            } catch (RuntimeException ignored) {
                ready.failed = true;
            }
            Snapshot shown = ready;
            locator.executors().main().execute(() -> show(shown));
        });
    }

    private Snapshot read(ServiceLocator locator) {
        AppDatabase db = locator.database();
        Snapshot ready = new Snapshot();
        StoreConfigEntity store = db.configDao().getStore();
        if (store != null) {
            ready.storeName = store.storeName;
            ready.storeCode = store.storeCode;
            ready.storeLocation = store.storeLocation;
            ready.configVersion = store.configVersion;
            ready.serverPins = "SERVER".equals(store.pinMode);
        }
        ready.registered = BuildConfig.USE_MOCK_API
                || !locator.accessTokens().getToken().isEmpty();
        String base = db.settingDao().get(SettingKeys.API_BASE_URL);
        ready.baseUrl = base == null ? "" : base;
        ready.defaults = SettingsRules.defaultsInUse(
                db.settingDao().get(SettingKeys.SYSTEM_PIN_SALT),
                db.settingDao().get(SettingKeys.SYSTEM_PIN_HASH),
                db.settingDao().get(SettingKeys.MASTER_PIN_SALT),
                db.settingDao().get(SettingKeys.MASTER_PIN_HASH),
                iterations(db.settingDao().get(SettingKeys.PIN_ITERATIONS)));
        ready.deviceId = text(db.settingDao().get(SettingKeys.DEVICE_ID));
        ready.lastPost = text(db.settingDao().get(SettingKeys.LAST_SUCCESS_POST_AT));
        ready.lastPromoSync = text(db.settingDao().get(SettingKeys.LAST_PROMO_SYNC_AT));
        ready.lastPromoCount = text(db.settingDao().get(SettingKeys.LAST_PROMO_SYNC_COUNT));
        ready.waiting = db.outboxDao().countWaiting();
        ready.attention = db.outboxDao().countNeedsAttention();
        ready.lastError = text(db.outboxDao().latestError());
        ready.dimSec = IdleController.seconds(db.settingDao().get(SettingKeys.DIM_AFTER_SEC), IdleController.DEFAULT_DIM_SEC);
        ready.lockSec = IdleController.seconds(db.settingDao().get(SettingKeys.LOCK_AFTER_SEC), IdleController.DEFAULT_LOCK_SEC);
        ready.itemCount = db.itemDao().count();
        List<PromoEntity> promoRows = db.configDao().promos();
        int active = 0;
        if (promoRows != null) {
            for (PromoEntity promo : promoRows) {
                if (promo.active) {
                    active++;
                }
            }
            for (PromoEntity promo : SettingsRules.shownPromos(promoRows)) {
                ready.promoRows.add(new PromoLine(promo.promoCode, promo.displayName, promo.role,
                        promo.displayName + " · " + promo.promoCode + " · " + promo.role
                                + " · " + promo.sortOrder));
            }
        }
        ready.promoOverflow = active > SettingsRules.SHOWN_PROMOS;
        File file = locator.appContext().getDatabasePath(AppDatabase.NAME);
        ready.dbBytes = file.exists() ? file.length() : 0L;
        return ready;
    }

    private void show(Snapshot ready) {
        if (!isAdded()) {
            return;
        }
        snapshot = ready;
        TextView chip = getView() == null ? null : getView().findViewById(R.id.store_chip);
        if (chip != null) {
            chip.setText(ready.storeCode.isEmpty() ? getString(R.string.store_empty) : ready.storeCode);
        }
        pinHint.setVisibility(ready.defaults ? View.VISIBLE : View.GONE);
        storeBody.setText(ready.storeName + "\n" + ready.storeCode + "\n" + ready.storeLocation);
        storeEdit.setVisibility(SettingsRules.storeEditable(BuildConfig.USE_MOCK_API, ready.registered)
                ? View.VISIBLE : View.GONE);
        if (ready.lastPromoSync.isEmpty()) {
            promoSyncBody.setText(getString(R.string.settings_promo_sync_body,
                    getString(R.string.settings_never), "0"));
        } else {
            String count = ready.lastPromoCount.isEmpty() ? "0" : ready.lastPromoCount;
            promoSyncBody.setText(getString(R.string.settings_promo_sync_body, ready.lastPromoSync, count));
        }
        fillPromos(ready.promoRows);
        if (ready.promoOverflow) {
            promos.addView(line(getString(R.string.settings_promo_cap)));
        }
        url.setText(ready.baseUrl.isEmpty() ? getString(R.string.settings_base_url) : ready.baseUrl);
        boolean localPins = !ready.serverPins;
        managed.setVisibility(localPins ? View.GONE : View.VISIBLE);
        systemPin.setVisibility(localPins ? View.VISIBLE : View.GONE);
        masterPin.setVisibility(localPins ? View.VISIBLE : View.GONE);
        paintScanner(getActivity() instanceof KioskActivity
                ? ((KioskActivity) getActivity()).scannerState().getValue() : null);
        String last = ready.lastPost.isEmpty() ? getString(R.string.settings_never) : ready.lastPost;
        String error = ready.lastError.isEmpty() ? "" : ready.lastError;
        syncBody.setText(getString(R.string.settings_sync_body, last, ready.waiting, ready.attention, error));
        paintKiosk();
        aboutBody.setText(getString(R.string.settings_about_body, BuildConfig.VERSION_NAME, ready.deviceId,
                ready.configVersion, ready.itemCount, kb(ready.dbBytes)));
        if (ready.failed && getView() != null) {
            Snackbar.make(getView(), R.string.storage_error, Snackbar.LENGTH_LONG).show();
        }
    }

    private void fillPromos(List<PromoLine> rows) {
        promos.removeAllViews();
        if (rows.isEmpty()) {
            promos.addView(line(getString(R.string.store_empty)));
            return;
        }
        for (PromoLine row : rows) {
            TextView view = line(row.label);
            view.setOnClickListener(v -> showPromoMenu(view, row));
            promos.addView(view);
        }
    }

    private void showPromoMenu(View anchor, PromoLine row) {
        PopupMenu menu = new PopupMenu(requireContext(), anchor);
        menu.getMenu().add(0, 1, 0, R.string.settings_promo_edit);
        menu.getMenu().add(0, 2, 1, R.string.settings_promo_remove);
        menu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                open("promo-manual", PromoManualSheet.create(row.code, row.name, row.role, true));
                return true;
            }
            if (item.getItemId() == 2) {
                PromoManualSheet.confirmDelete(this, row.code, this::load);
                return true;
            }
            return false;
        });
        menu.show();
    }

    private void syncPromos() {
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            Result<PromoRepository.SyncResult> result;
            try {
                result = locator.promos().syncPromos(null);
            } catch (RuntimeException e) {
                result = Result.fail("storage");
            }
            Result<PromoRepository.SyncResult> ready = result;
            locator.executors().main().execute(() -> {
                if (!isAdded()) {
                    return;
                }
                if (ready != null && ready.isOk() && ready.value != null) {
                    snackText(getString(R.string.settings_promo_sync_ok, ready.value.count));
                    load();
                } else {
                    String message = ready == null || ready.error == null ? "storage" : ready.error;
                    snackText(getString(R.string.settings_promo_sync_fail, message));
                }
            });
        });
    }

    private void paintKiosk() {
        if (!isAdded() || !(getActivity() instanceof KioskActivity)) {
            return;
        }
        KioskActivity activity = (KioskActivity) getActivity();
        com.macjim.saleskiosk.kiosk.KioskManager kiosk = ServiceLocator.get().kiosk();
        boolean owner = kiosk.isDeviceOwner();
        pinning.setVisibility(LockTaskGate.fullLock(owner, kiosk.lockTaskPermitted()) ? View.GONE : View.VISIBLE);
        boolean lockTask = KioskManager.lockTaskOn(activity);
        boolean maintenance = activity.maintenanceOn();
        kioskBody.setText(getString(R.string.settings_kiosk_body,
                getString(owner ? R.string.settings_yes : R.string.settings_no),
                getString(lockTask ? R.string.settings_on : R.string.settings_off),
                snapshot.dimSec, snapshot.lockSec));
        // Bluetooth pairing lives in the Scanner card and stays always visible.
        bluetooth.setVisibility(View.VISIBLE);
        wifi.setVisibility(maintenance ? View.VISIBLE : View.GONE);
        boolean removable = SettingsRules.canRemoveOwner(BuildConfig.DEBUG, activity.getApplicationInfo().flags);
        // Only clutter the UI when this device is actually device-owner and can clear it.
        removeOwner.setVisibility(owner && removable ? View.VISIBLE : View.GONE);
    }

    private void paintScanner(com.macjim.saleskiosk.scanner.ScannerDeviceTracker.ScannerState state) {
        if (!isAdded()) {
            return;
        }
        boolean connected = state != null && state.connected;
        String name = state == null || state.name.isEmpty() ? "" : "\n" + state.name;
        scannerBody.setText(getString(connected ? R.string.settings_scanner_on : R.string.settings_scanner_off) + name);
        if (!scanLine.isEmpty()) {
            scanResult.setText(getString(R.string.settings_test_scan) + "\n" + scanLine);
        }
    }

    private void testLogin() {
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            DeviceSession.LoginHit hit;
            try {
                hit = DeviceSession.testLogin(locator.appContext(), locator.database(),
                        locator.accessTokens());
            } catch (RuntimeException e) {
                hit = new DeviceSession.LoginHit(false, 0L, "storage");
            }
            DeviceSession.LoginHit ready = hit;
            locator.executors().main().execute(() -> {
                if (!isAdded()) {
                    return;
                }
                health.setVisibility(View.VISIBLE);
                if (ready.ok) {
                    health.setText(getString(R.string.settings_login_ok, ready.latencyMs));
                    load();
                } else if ("offline".equals(ready.message)) {
                    health.setText(R.string.settings_offline);
                } else if ("storage".equals(ready.message)) {
                    health.setText(R.string.storage_error);
                } else {
                    String msg = ready.message.isEmpty() ? getString(R.string.storage_error) : ready.message;
                    health.setText(getString(R.string.settings_login_fail, msg, ready.latencyMs));
                }
            });
        });
    }

    private void removeOwner() {
        if (!(getActivity() instanceof KioskActivity)) {
            return;
        }
        KioskActivity activity = (KioskActivity) getActivity();
        if (!SettingsRules.canRemoveOwner(BuildConfig.DEBUG, activity.getApplicationInfo().flags)) {
            snack(R.string.settings_owner_kept);
            return;
        }
        boolean cleared;
        try {
            cleared = ServiceLocator.get().kiosk().clearDeviceOwner();
        } catch (SecurityException e) {
            cleared = false;
        }
        snack(cleared ? R.string.settings_owner_removed : R.string.settings_owner_kept);
        paintKiosk();
    }

    /**
     * One-tap Bluetooth pairing from Settings › Scanner. If lock task is active and
     * maintenance is not yet on, start the 5-minute maintenance window first so Android
     * Bluetooth settings can open, then launch {@link Settings#ACTION_BLUETOOTH_SETTINGS}.
     */
    private void openBluetoothSettings() {
        if (!(getActivity() instanceof KioskActivity)) {
            return;
        }
        KioskActivity activity = (KioskActivity) getActivity();
        boolean lockTask = KioskManager.lockTaskOn(activity);
        if (lockTask && !activity.maintenanceOn()) {
            activity.beginMaintenance();
            snack(R.string.settings_maintenance_on);
            paintKiosk();
        }
        startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
    }

    private void openSystem(String action) {
        if (!(getActivity() instanceof KioskActivity) || !((KioskActivity) getActivity()).maintenanceOn()) {
            return;
        }
        startActivity(new Intent(action));
    }

    private void openStore() {
        open("store", StoreSettingsSheet.create(snapshot.storeName, snapshot.storeCode, snapshot.storeLocation));
    }

    private void open(String tag, Fragment sheet) {
        if (getChildFragmentManager().findFragmentByTag(tag) != null) {
            return;
        }
        if (sheet instanceof com.macjim.saleskiosk.ui.common.BaseSheet) {
            ((com.macjim.saleskiosk.ui.common.BaseSheet) sheet).show(getChildFragmentManager(), tag);
        }
    }

    private TextView line(String text) {
        TextView view = new TextView(requireContext());
        view.setText(text);
        view.setTextColor(requireContext().getColor(R.color.text_primary));
        view.setTextSize(14f);
        view.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        int pad = Math.round(10f * getResources().getDisplayMetrics().density);
        view.setPadding(0, pad, 0, pad);
        view.setMinHeight(getResources().getDimensionPixelSize(R.dimen.min_touch));
        view.setGravity(android.view.Gravity.CENTER_VERTICAL);
        view.setBackgroundResource(R.drawable.bg_card);
        return view;
    }

    private void wireMock(CheckBox box, java.util.function.Consumer<Boolean> toggle) {
        box.setOnCheckedChangeListener((CompoundButton button, boolean checked) -> toggle.accept(checked));
    }

    private boolean online() {
        ConnectivityManager connectivity = (ConnectivityManager)
                requireContext().getSystemService(Context.CONNECTIVITY_SERVICE);
        Network network = connectivity == null ? null : connectivity.getActiveNetwork();
        return network != null;
    }

    private void snack(int message) {
        if (getView() != null) {
            Snackbar.make(getView(), message, Snackbar.LENGTH_LONG).show();
        }
    }

    private void snackText(String message) {
        if (getView() != null) {
            Snackbar.make(getView(), message, Snackbar.LENGTH_LONG).show();
        }
    }

    private static int iterations(String raw) {
        try {
            return Integer.parseInt(raw);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    private static String text(String raw) {
        return raw == null ? "" : raw;
    }

    private static String kb(long bytes) {
        if (bytes < 1024L) {
            return bytes + " B";
        }
        return (bytes / 1024L) + " KB";
    }

    private static final class PromoLine {
        private final String code;
        private final String name;
        private final String role;
        private final String label;

        private PromoLine(String code, String name, String role, String label) {
            this.code = code == null ? "" : code;
            this.name = name == null ? "" : name;
            this.role = role == null ? "" : role;
            this.label = label == null ? "" : label;
        }
    }

    private static final class Snapshot {
        private String storeName = "";
        private String storeCode = "";
        private String storeLocation = "";
        private String baseUrl = "";
        private String deviceId = "";
        private String lastPost = "";
        private String lastError = "";
        private String lastPromoSync = "";
        private String lastPromoCount = "";
        private boolean registered;
        private boolean defaults;
        private boolean serverPins;
        private boolean promoOverflow;
        private boolean failed;
        private int configVersion;
        private int itemCount;
        private int waiting;
        private int attention;
        private int dimSec = IdleController.DEFAULT_DIM_SEC;
        private int lockSec = IdleController.DEFAULT_LOCK_SEC;
        private long dbBytes;
        private final ArrayList<PromoLine> promoRows = new ArrayList<>();
    }
}
