package com.macjim.saleskiosk.ui.recon;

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
import androidx.fragment.app.Fragment;

import com.google.android.material.snackbar.Snackbar;
import com.macjim.saleskiosk.BuildConfig;
import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.core.Money;
import com.macjim.saleskiosk.core.StatusMachine;
import com.macjim.saleskiosk.sync.BatchBuilder;
import com.macjim.saleskiosk.sync.BatchSubmit;
import com.macjim.saleskiosk.sync.DayDataLoader;
import com.macjim.saleskiosk.ui.common.BaseSheet;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Reviews the promos that will be queued, then saves the batch on the phone. */
public class SubmitReviewSheet extends BaseSheet {

    private static final String ARG_DATE = "date";
    private static final String ARG_CODES = "codes";

    public static SubmitReviewSheet create(String date, List<String> codes) {
        SubmitReviewSheet sheet = new SubmitReviewSheet();
        Bundle args = new Bundle();
        args.putString(ARG_DATE, date);
        args.putStringArrayList(ARG_CODES, new ArrayList<>(codes));
        sheet.setArguments(args);
        return sheet;
    }

    private String date = "";
    private ArrayList<String> codes = new ArrayList<>();
    private TextView error;
    private View send;
    private boolean saving;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_submit, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Bundle args = getArguments();
        date = args == null ? "" : args.getString(ARG_DATE, "");
        codes = args == null ? new ArrayList<>() : args.getStringArrayList(ARG_CODES);
        if (codes == null) {
            codes = new ArrayList<>();
        }
        error = view.findViewById(R.id.submit_error);
        send = view.findViewById(R.id.submit_send);
        view.findViewById(R.id.submit_cancel).setOnClickListener(v -> dismiss());
        send.setOnClickListener(v -> confirm());
        load();
    }

    private void load() {
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            BatchSubmit.Outcome outcome = BatchSubmit.preview(
                    locator.database(), date, codes,
                    locator.clock().nowManila().toInstant().toEpochMilli(),
                    BuildConfig.VERSION_NAME);
            locator.executors().main().execute(() -> show(outcome));
        });
    }

    private void show(BatchSubmit.Outcome outcome) {
        if (!isAdded() || getView() == null) {
            return;
        }
        if (outcome == null || !outcome.ok() || outcome.loaded == null || outcome.built == null) {
            error.setVisibility(View.VISIBLE);
            error.setText(R.string.storage_error);
            send.setEnabled(false);
            return;
        }
        TextView store = getView().findViewById(R.id.submit_store);
        TextView dateView = getView().findViewById(R.id.submit_date);
        TextView cashier = getView().findViewById(R.id.submit_cashier);
        LinearLayout promos = getView().findViewById(R.id.submit_promos);
        TextView totals = getView().findViewById(R.id.submit_totals);
        TextView warning = getView().findViewById(R.id.submit_warning);
        store.setText(outcome.loaded.storeName + " · " + outcome.loaded.input.storeCode);
        LocalDate parsed = LocalDate.parse(date);
        dateView.setText(BusinessDates.headerLabel(parsed));
        cashier.setText(getString(R.string.cashier_chip,
                outcome.loaded.cashierName.isEmpty()
                        ? getString(R.string.store_empty) : outcome.loaded.cashierName));
        promos.removeAllViews();
        for (DayDataLoader.PromoLine row : outcome.loaded.promos) {
            TextView line = new TextView(requireContext());
            String detail = row.dayOff
                    ? getString(R.string.submit_day_off, row.name)
                    : getString(R.string.submit_promo, row.name, row.qty,
                    Money.toDisplay(row.netCents), Money.toDisplay(row.cashCents),
                    Money.toDisplay(row.cardCents));
            line.setText(detail);
            line.setTextColor(requireContext().getColor(R.color.text_primary));
            line.setPadding(0, 8, 0, 8);
            promos.addView(line);
        }
        BatchBuilder.Built built = outcome.built;
        totals.setText(getString(R.string.submit_totals, built.lineCount, built.qty,
                Money.toDisplay(built.netCents), Money.toDisplay(built.cashCents),
                Money.toDisplay(built.cardCents)));
        if (built.unknownItems > 0) {
            warning.setVisibility(View.VISIBLE);
            warning.setText(getString(R.string.submit_unknown, built.unknownItems));
        }
    }

    private void confirm() {
        if (saving) {
            return;
        }
        saving = true;
        send.setEnabled(false);
        boolean network = online();
        Context app = requireContext().getApplicationContext();
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            BatchSubmit.Outcome outcome = BatchSubmit.confirm(
                    app,
                    locator.database(), date, codes,
                    locator.clock().nowManila().toInstant().toEpochMilli(),
                    BuildConfig.VERSION_NAME);
            locator.executors().main().execute(() -> finished(outcome, network));
        });
    }

    private void finished(BatchSubmit.Outcome outcome, boolean network) {
        saving = false;
        if (!isAdded()) {
            return;
        }
        send.setEnabled(true);
        if (outcome != null && outcome.ok()) {
            Fragment parent = getParentFragment();
            dismiss();
            int message = network ? R.string.submit_sending : R.string.submit_offline;
            if (parent != null && parent.getView() != null) {
                Snackbar.make(parent.getView(), message, Snackbar.LENGTH_LONG).show();
                parent.onResume();
            }
            return;
        }
        error.setVisibility(View.VISIBLE);
        String code = outcome == null ? "storage" : outcome.error;
        error.setText(StatusMachine.ERR_BALANCE.equals(code)
                ? getString(R.string.recon_help)
                : getString(R.string.promo_status_blocked));
        if ("storage".equals(code)) {
            error.setText(R.string.storage_error);
        }
    }

    private boolean online() {
        ConnectivityManager connectivity = (ConnectivityManager)
                requireContext().getSystemService(Context.CONNECTIVITY_SERVICE);
        Network network = connectivity == null ? null : connectivity.getActiveNetwork();
        return network != null;
    }
}
