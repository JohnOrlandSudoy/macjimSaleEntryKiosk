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
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.snackbar.Snackbar;
import com.macjim.saleskiosk.BuildConfig;
import com.macjim.saleskiosk.KioskActivity;
import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.data.api.DeviceTokenStore;
import com.macjim.saleskiosk.data.api.MockToggles;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.data.db.entity.CashierEntity;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;
import com.macjim.saleskiosk.data.repo.DeviceSession;
import com.macjim.saleskiosk.kiosk.IdleController;
import com.macjim.saleskiosk.kiosk.KioskManager;
import com.macjim.saleskiosk.kiosk.LockTaskGate;
import com.macjim.saleskiosk.scanner.ScanRouter;
import com.macjim.saleskiosk.scanner.ScannerDot;
import com.macjim.saleskiosk.sync.SyncScheduler;

import java.io.File;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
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
    private TextView token;
    private TextView health;
    private TextView managed;
    private TextView scannerBody;
    private TextView scanResult;
    private TextView syncBody;
    private TextView kioskBody;
    private TextView aboutBody;
    private View storeEdit;
    private View cashierAdd;
    private View systemPin;
    private View masterPin;
    private View bluetooth;
    private View wifi;
    private View removeOwner;
    private LinearLayout cashiers;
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
        token = view.findViewById(R.id.settings_token);
        health = view.findViewById(R.id.settings_health);
        managed = view.findViewById(R.id.settings_managed);
        scannerBody = view.findViewById(R.id.settings_scanner_body);
        scanResult = view.findViewById(R.id.settings_scan_result);
        syncBody = view.findViewById(R.id.settings_sync_body);
        kioskBody = view.findViewById(R.id.settings_kiosk_body);
        aboutBody = view.findViewById(R.id.settings_about_body);
        storeEdit = view.findViewById(R.id.settings_store_edit);
        cashierAdd = view.findViewById(R.id.settings_cashier_add);
        systemPin = view.findViewById(R.id.settings_system_pin);
        masterPin = view.findViewById(R.id.settings_master_pin);
        bluetooth = view.findViewById(R.id.settings_bluetooth);
        wifi = view.findViewById(R.id.settings_wifi);
        removeOwner = view.findViewById(R.id.settings_remove_owner);
        cashiers = view.findViewById(R.id.settings_cashiers);
        promos = view.findViewById(R.id.settings_promos);
        storeEdit.setOnClickListener(v -> openStore());
        cashierAdd.setOnClickListener(v -> open("cashier", new CashierEditSheet()));
        view.findViewById(R.id.settings_url_edit).setOnClickListener(v -> open("api-url", ApiSettingsSheet.url()));
        view.findViewById(R.id.settings_register).setOnClickListener(v -> open("register", new RegisterDeviceSheet()));
        view.findViewById(R.id.settings_rotate).setOnClickListener(v -> rotate());
        view.findViewById(R.id.settings_paste).setOnClickListener(v -> open("paste", ApiSettingsSheet.paste()));
        view.findViewById(R.id.settings_test).setOnClickListener(v -> testConnection());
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
        bluetooth.setOnClickListener(v -> openSystem(Settings.ACTION_BLUETOOTH_SETTINGS));
        wifi.setOnClickListener(v -> openSystem(Settings.ACTION_WIFI_SETTINGS));
        removeOwner.setOnClickListener(v -> removeOwner());
        view.findViewById(R.id.settings_idle).setOnClickListener(v ->
                open("idle", MaintenanceSheet.create(snapshot.dimSec, snapshot.lockSec)));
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
        String rawToken = new DeviceTokenStore(locator.appContext()).get();
        ready.registered = rawToken != null && !rawToken.isEmpty();
        ready.tokenMask = SettingsRules.maskToken(rawToken);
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
        ready.waiting = db.outboxDao().countWaiting();
        ready.attention = db.outboxDao().countNeedsAttention();
        ready.lastError = text(db.outboxDao().latestError());
        ready.dimSec = IdleController.seconds(db.settingDao().get(SettingKeys.DIM_AFTER_SEC), IdleController.DEFAULT_DIM_SEC);
        ready.lockSec = IdleController.seconds(db.settingDao().get(SettingKeys.LOCK_AFTER_SEC), IdleController.DEFAULT_LOCK_SEC);
        ready.itemCount = db.itemDao().count();
        List<CashierEntity> cashierRows = db.configDao().cashiers();
        if (cashierRows != null) {
            for (CashierEntity cashier : cashierRows) {
                String line = cashier.name + (cashier.active ? " · active" : " · inactive");
                if (cashier.localOnly) {
                    line = line + " · local";
                }
                ready.cashiers.add(line);
            }
        }
        List<PromoEntity> promoRows = db.configDao().promos();
        int active = 0;
        if (promoRows != null) {
            for (PromoEntity promo : promoRows) {
                if (promo.active) {
                    active++;
                }
            }
            for (PromoEntity promo : SettingsRules.shownPromos(promoRows)) {
                ready.promos.add(promo.displayName + " · " + promo.promoCode + " · " + promo.role
                        + " · " + promo.sortOrder);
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
        cashierAdd.setVisibility(BuildConfig.USE_MOCK_API ? View.VISIBLE : View.GONE);
        fill(cashiers, ready.cashiers);
        fill(promos, ready.promos);
        if (ready.promoOverflow) {
            promos.addView(line(getString(R.string.settings_promo_cap)));
        }
        url.setText(ready.baseUrl.isEmpty() ? getString(R.string.settings_base_url) : ready.baseUrl);
        token.setText(ready.tokenMask.isEmpty()
                ? getString(R.string.settings_token_empty)
                : getString(R.string.settings_token_mask, ready.tokenMask));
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
        bluetooth.setVisibility(maintenance ? View.VISIBLE : View.GONE);
        wifi.setVisibility(maintenance ? View.VISIBLE : View.GONE);
        boolean removable = SettingsRules.canRemoveOwner(BuildConfig.DEBUG, activity.getApplicationInfo().flags);
        removeOwner.setVisibility(removable ? View.VISIBLE : View.GONE);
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

    private void rotate() {
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            DeviceSession.Outcome outcome;
            try {
                outcome = DeviceSession.rotate(locator.database(), locator.api(),
                        new DeviceTokenStore(locator.appContext()));
            } catch (RuntimeException e) {
                outcome = new DeviceSession.Outcome(false, "storage");
            }
            DeviceSession.Outcome ready = outcome;
            locator.executors().main().execute(() -> {
                if (!isAdded()) {
                    return;
                }
                if (ready.ok) {
                    snack(R.string.settings_rotated);
                    load();
                    return;
                }
                if ("missing".equals(ready.message)) {
                    snack(R.string.settings_rotate_first);
                } else if ("offline".equals(ready.message)) {
                    snack(R.string.settings_offline);
                } else if ("http".equals(ready.message) || "storage".equals(ready.message) || ready.message.isEmpty()) {
                    snack(R.string.storage_error);
                } else if (getView() != null) {
                    Snackbar.make(getView(), ready.message, Snackbar.LENGTH_LONG).show();
                }
            });
        });
    }

    private void testConnection() {
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            DeviceSession.HealthHit hit;
            try {
                hit = DeviceSession.health(locator.api());
            } catch (RuntimeException e) {
                hit = new DeviceSession.HealthHit(false, "", 0L, "storage");
            }
            DeviceSession.HealthHit ready = hit;
            locator.executors().main().execute(() -> {
                if (!isAdded()) {
                    return;
                }
                health.setVisibility(View.VISIBLE);
                if (ready.ok) {
                    health.setText(getString(R.string.settings_health, ready.serverTime, ready.latencyMs));
                } else if ("offline".equals(ready.message)) {
                    health.setText(R.string.settings_offline);
                } else {
                    health.setText(ready.message.isEmpty() ? getString(R.string.storage_error) : ready.message);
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

    private void fill(LinearLayout list, List<String> rows) {
        list.removeAllViews();
        if (rows.isEmpty()) {
            list.addView(line(getString(R.string.store_empty)));
            return;
        }
        for (String row : rows) {
            list.addView(line(row));
        }
    }

    private TextView line(String text) {
        TextView view = new TextView(requireContext());
        view.setText(text);
        view.setTextColor(requireContext().getColor(R.color.text_primary));
        view.setPadding(0, 8, 0, 0);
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

    private static final class Snapshot {
        private String storeName = "";
        private String storeCode = "";
        private String storeLocation = "";
        private String tokenMask = "";
        private String baseUrl = "";
        private String deviceId = "";
        private String lastPost = "";
        private String lastError = "";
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
        private final java.util.ArrayList<String> cashiers = new java.util.ArrayList<>();
        private final java.util.ArrayList<String> promos = new java.util.ArrayList<>();
    }
}
