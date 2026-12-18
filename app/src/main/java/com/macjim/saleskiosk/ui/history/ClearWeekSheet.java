package com.macjim.saleskiosk.ui.history;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.snackbar.Snackbar;
import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.data.repo.ClearRequests;
import com.macjim.saleskiosk.ui.common.BaseSheet;

/** Reason, then local archive. The master PIN was already accepted. */
public class ClearWeekSheet extends BaseSheet {

    private static final String ARG_WEEK = "week";

    public static ClearWeekSheet create(String weekKey) {
        ClearWeekSheet sheet = new ClearWeekSheet();
        Bundle args = new Bundle();
        args.putString(ARG_WEEK, weekKey);
        sheet.setArguments(args);
        return sheet;
    }

    private EditText reason;
    private TextView error;
    private boolean saving;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_clear_week, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (getDialog() != null && getDialog().getWindow() != null) {
            getDialog().getWindow().setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                            | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        reason = view.findViewById(R.id.clear_reason);
        error = view.findViewById(R.id.clear_error);
        view.findViewById(R.id.clear_cancel).setOnClickListener(v -> dismiss());
        TextView send = view.findViewById(R.id.clear_send);
        send.setText(R.string.clear_confirm);
        send.setOnClickListener(v -> send());
    }

    private void send() {
        if (saving) {
            return;
        }
        String text = reason.getText() == null ? "" : reason.getText().toString().trim();
        if (text.isEmpty()) {
            error.setVisibility(View.VISIBLE);
            error.setText(R.string.clear_reason);
            return;
        }
        saving = true;
        String week = getArguments() == null ? "" : getArguments().getString(ARG_WEEK, "");
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            ClearRequests.Outcome outcome;
            try {
                long now = locator.clock().nowManila().toInstant().toEpochMilli();
                outcome = ClearRequests.request(locator.database(), locator.api(), week, text, now, false);
            } catch (RuntimeException e) {
                outcome = new ClearRequests.Outcome("storage", null);
            }
            ClearRequests.Outcome ready = outcome;
            locator.executors().main().execute(() -> finished(ready));
        });
    }

    private void finished(ClearRequests.Outcome outcome) {
        saving = false;
        if (!isAdded()) {
            return;
        }
        if ("storage".equals(outcome.status)) {
            error.setVisibility(View.VISIBLE);
            error.setText(R.string.storage_error);
            return;
        }
        Fragment parent = getParentFragment();
        dismiss();
        if (parent != null && parent.getView() != null) {
            Snackbar.make(parent.getView(), R.string.clear_approved, Snackbar.LENGTH_LONG).show();
            parent.onResume();
        }
    }
}
