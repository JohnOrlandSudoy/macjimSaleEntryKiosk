package com.macjim.saleskiosk.ui.settings;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.macjim.saleskiosk.KioskActivity;
import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.data.db.entity.OutboxBatchEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;
import com.macjim.saleskiosk.scanner.ScannerDot;
import com.macjim.saleskiosk.sync.OutboxFix;
import com.macjim.saleskiosk.sync.OutboxSync;
import com.macjim.saleskiosk.sync.SyncApply;
import com.macjim.saleskiosk.sync.SyncScheduler;

import java.time.LocalDate;
import java.util.List;

/** Outbox list. Sync now sends queued batches. Fix drops one failed batch and frees its promos. */
public class SyncStatusFragment extends Fragment {

    private TextView auth;
    private TextView notice;
    private TextView empty;
    private LinearLayout rows;
    private TextView offline;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_sync, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        auth = view.findViewById(R.id.sync_auth);
        notice = view.findViewById(R.id.sync_notice);
        empty = view.findViewById(R.id.sync_empty);
        rows = view.findViewById(R.id.sync_rows);
        offline = view.findViewById(R.id.offline_label);
        view.findViewById(R.id.sync_back).setOnClickListener(v -> {
            if (getActivity() instanceof KioskActivity) {
                ((KioskActivity) getActivity()).showHome();
            }
        });
        view.findViewById(R.id.sync_close).setOnClickListener(v -> {
            if (getActivity() instanceof KioskActivity) {
                ((KioskActivity) getActivity()).showHome();
            }
        });
        view.findViewById(R.id.sync_now).setOnClickListener(v -> syncNow());
        if (getActivity() instanceof KioskActivity) {
            ScannerDot.watch(view.findViewById(R.id.scanner_dot),
                    ((KioskActivity) getActivity()).scannerState(), getViewLifecycleOwner());
        }
        ServiceLocator.get().database().outboxDao().observeAll()
                .observe(getViewLifecycleOwner(), this::showRows);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!(getActivity() instanceof KioskActivity)) {
            return;
        }
        KioskActivity activity = (KioskActivity) getActivity();
        if (!activity.isUnlocked()) {
            activity.lock();
            return;
        }
        offline.setVisibility(online() ? View.GONE : View.VISIBLE);
        loadChrome();
    }

    private void showRows(List<OutboxBatchEntity> list) {
        if (!isAdded()) {
            return;
        }
        rows.removeAllViews();
        boolean any = list != null && !list.isEmpty();
        empty.setVisibility(any ? View.GONE : View.VISIBLE);
        boolean differs = false;
        if (list != null) {
            LayoutInflater inflater = LayoutInflater.from(requireContext());
            for (OutboxBatchEntity row : list) {
                if (OutboxSync.ACCEPTED.equals(row.state) && row.lastError != null && !row.lastError.isEmpty()) {
                    differs = true;
                }
                rows.addView(inflateRow(inflater, row));
            }
        }
        notice.setVisibility(differs ? View.VISIBLE : View.GONE);
    }

    private View inflateRow(LayoutInflater inflater, OutboxBatchEntity row) {
        View view = inflater.inflate(R.layout.item_sync_row, rows, false);
        TextView date = view.findViewById(R.id.sync_date);
        TextView promos = view.findViewById(R.id.sync_promos);
        TextView state = view.findViewById(R.id.sync_state);
        TextView meta = view.findViewById(R.id.sync_meta);
        TextView error = view.findViewById(R.id.sync_error);
        View fix = view.findViewById(R.id.sync_fix);
        date.setText(label(row.businessDate));
        String store = SyncApply.storeCode(row.payloadJson);
        if (store.isEmpty()) {
            promos.setText(row.promoCodes);
        } else {
            promos.setText(store + " · " + row.businessDate);
        }
        state.setText(row.state);
        if (OutboxSync.NEEDS_ATTENTION.equals(row.state)) {
            state.setTextColor(ContextCompat.getColor(requireContext(), R.color.red));
        } else if (OutboxSync.ACCEPTED.equals(row.state)) {
            state.setTextColor(ContextCompat.getColor(requireContext(), R.color.green));
        } else {
            state.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
        }
        String next = "—";
        if (OutboxSync.QUEUED.equals(row.state) && row.nextAttemptAt > 0) {
            next = BusinessDates.isoOffset(row.nextAttemptAt);
        }
        String http = row.lastHttp == null ? "—" : Integer.toString(row.lastHttp);
        meta.setText(getString(R.string.sync_meta, row.attempts, next, http));
        if (row.lastError != null && !row.lastError.isEmpty()
                && !OutboxSync.ACCEPTED.equals(row.state)) {
            error.setVisibility(View.VISIBLE);
            error.setText(row.lastError);
        }
        if (OutboxSync.NEEDS_ATTENTION.equals(row.state)) {
            fix.setVisibility(View.VISIBLE);
            fix.setOnClickListener(v -> confirmFix(row));
        }
        return view;
    }

    private void confirmFix(OutboxBatchEntity row) {
        new MaterialAlertDialogBuilder(requireContext())
                .setMessage(R.string.sync_fix_confirm)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.sync_fix, (dialog, which) -> applyFix(row))
                .show();
    }

    private void applyFix(OutboxBatchEntity row) {
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            boolean ok;
            try {
                long now = locator.clock().nowManila().toInstant().toEpochMilli();
                ok = locator.database().runInTransaction(() -> OutboxFix.apply(locator.database(), row, now));
            } catch (RuntimeException e) {
                ok = false;
            }
            boolean done = ok;
            locator.executors().main().execute(() -> {
                if (isAdded() && !done && getView() != null) {
                    Snackbar.make(getView(), R.string.storage_error, Snackbar.LENGTH_LONG).show();
                }
            });
        });
    }

    private void syncNow() {
        if (!online()) {
            if (getView() != null) {
                Snackbar.make(getView(), R.string.submit_offline, Snackbar.LENGTH_LONG).show();
            }
            return;
        }
        ServiceLocator locator = ServiceLocator.get();
        Context app = requireContext().getApplicationContext();
        locator.executors().diskIO().execute(() -> {
            try {
                locator.database().outboxDao().releaseSending();
            } catch (RuntimeException ignored) {
                // The worker still posts rows that are already queued.
            }
            locator.executors().main().execute(() -> {
                SyncScheduler.enqueue(app);
                if (isAdded() && getView() != null) {
                    Snackbar.make(getView(), R.string.sync_started, Snackbar.LENGTH_LONG).show();
                }
            });
        });
    }

    private void loadChrome() {
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            boolean blocked = false;
            String store = "";
            try {
                blocked = "true".equals(locator.database().settingDao().get(SettingKeys.AUTH_REQUIRED));
                StoreConfigEntity config = locator.database().configDao().getStore();
                if (config != null) {
                    store = config.storeCode;
                }
            } catch (RuntimeException ignored) {
                blocked = false;
            }
            boolean showAuth = blocked;
            String code = store;
            locator.executors().main().execute(() -> {
                if (!isAdded()) {
                    return;
                }
                auth.setVisibility(showAuth ? View.VISIBLE : View.GONE);
                TextView chip = getView() == null ? null : getView().findViewById(R.id.store_chip);
                if (chip != null) {
                    chip.setText(code == null || code.isEmpty() ? getString(R.string.store_empty) : code);
                }
            });
        });
    }

    private String label(String date) {
        try {
            return BusinessDates.headerLabel(LocalDate.parse(date));
        } catch (RuntimeException e) {
            return date == null ? "" : date;
        }
    }

    private boolean online() {
        ConnectivityManager connectivity = (ConnectivityManager)
                requireContext().getSystemService(Context.CONNECTIVITY_SERVICE);
        Network network = connectivity == null ? null : connectivity.getActiveNetwork();
        return network != null;
    }
}
