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
import com.macjim.saleskiosk.sync.BatchSubmit;
import com.macjim.saleskiosk.ui.common.BaseSheet;

import java.time.LocalDate;
import java.util.ArrayList;

/** Reviews the full day batch, then queues validate-sales on the phone. */
public class SubmitReviewSheet extends BaseSheet {

    private static final String ARG_DATE = "date";

    public static SubmitReviewSheet create(String date) {
        SubmitReviewSheet sheet = new SubmitReviewSheet();
        Bundle args = new Bundle();
        args.putString(ARG_DATE, date);
        sheet.setArguments(args);
        return sheet;
    }

    private String date = "";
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
        error = view.findViewById(R.id.submit_error);
        send = view.findViewById(R.id.submit_send);
        view.findViewById(R.id.submit_cancel).setOnClickListener(v -> dismiss());
        send.setOnClickListener(v -> confirm());
        load();
    }

    private void load() {
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            LocalDate today = BusinessDates.todayManila(locator.clock());
            BatchSubmit.Outcome outcome = BatchSubmit.preview(locator.database(), date, today);
            locator.executors().main().execute(() -> show(outcome));
        });
    }

    private void show(BatchSubmit.Outcome outcome) {
        if (!isAdded() || getView() == null) {
            return;
        }
        if (outcome == null || !outcome.ok() || outcome.built == null) {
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
        store.setText(outcome.storeName + " · " + outcome.storeCode);
        LocalDate parsed = LocalDate.parse(date);
        dateView.setText(BusinessDates.headerLabel(parsed));
        cashier.setVisibility(View.GONE);
        promos.removeAllViews();
        int promoCount = outcome.promoCodes == null ? 0 : outcome.promoCodes.size();
        TextView promoLine = new TextView(requireContext());
        promoLine.setText(getString(R.string.submit_day_promos, promoCount));
        promoLine.setTextColor(requireContext().getColor(R.color.text_primary));
        promoLine.setPadding(0, 8, 0, 8);
        promos.addView(promoLine);
        BatchSubmit.Outcome built = outcome;
        totals.setText(getString(R.string.submit_day_totals, built.built.lineCount,
                Money.toDisplay(built.built.netCents)));
        warning.setVisibility(View.GONE);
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
            long now = locator.clock().nowManila().toInstant().toEpochMilli();
            LocalDate today = BusinessDates.todayManila(locator.clock());
            BatchSubmit.Outcome outcome = BatchSubmit.confirm(
                    app, locator.database(), date, today, now);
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
        if (BatchSubmit.ERR_READY.equals(code) || BatchSubmit.ERR_DAY.equals(code)
                || BatchSubmit.ERR_BUSY.equals(code)) {
            error.setText(getString(R.string.recon_help));
        } else if (StatusMachine.ERR_BALANCE.equals(code)) {
            error.setText(getString(R.string.recon_help));
        } else if (StatusMachine.ERR_LOCKED.equals(code)) {
            error.setText(R.string.promo_status_blocked);
        } else if ("storage".equals(code)) {
            error.setText(R.string.storage_error);
        } else {
            error.setText(R.string.promo_status_blocked);
        }
    }

    private boolean online() {
        ConnectivityManager connectivity = (ConnectivityManager)
                requireContext().getSystemService(Context.CONNECTIVITY_SERVICE);
        Network network = connectivity == null ? null : connectivity.getActiveNetwork();
        return network != null;
    }
}