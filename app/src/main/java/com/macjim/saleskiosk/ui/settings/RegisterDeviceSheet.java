package com.macjim.saleskiosk.ui.settings;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.snackbar.Snackbar;
import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.data.api.DeviceTokenStore;
import com.macjim.saleskiosk.data.repo.DeviceSession;
import com.macjim.saleskiosk.sync.PullWorker;
import com.macjim.saleskiosk.ui.common.BaseSheet;
import com.macjim.saleskiosk.ui.common.NumPadView;

/** Six-digit pairing code. A success stores the token and starts a pull. */
public class RegisterDeviceSheet extends BaseSheet {

    private final StringBuilder digits = new StringBuilder();
    private TextView value;
    private TextView error;
    private boolean saving;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_digits, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        TextView title = view.findViewById(R.id.digits_title);
        title.setText(R.string.settings_pairing);
        value = view.findViewById(R.id.digits_value);
        error = view.findViewById(R.id.digits_error);
        NumPadView pad = view.findViewById(R.id.digits_pad);
        pad.setListener(new NumPadView.Listener() {
            @Override
            public void onDigit(char digit) {
                if (saving || digits.length() >= 6) {
                    return;
                }
                digits.append(digit);
                paint();
                if (digits.length() == 6) {
                    send();
                }
            }

            @Override
            public void onClear() {
                digits.setLength(0);
                paint();
            }

            @Override
            public void onBackspace() {
                if (digits.length() > 0) {
                    digits.setLength(digits.length() - 1);
                    paint();
                }
            }
        });
        view.findViewById(R.id.digits_cancel).setOnClickListener(v -> dismiss());
        paint();
    }

    private void paint() {
        StringBuilder dots = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            dots.append('•');
        }
        value.setText(dots.toString());
    }

    private void send() {
        saving = true;
        String code = digits.toString();
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            DeviceSession.Outcome outcome;
            try {
                outcome = DeviceSession.register(locator.database(), locator.api(),
                        new DeviceTokenStore(locator.appContext()), code);
            } catch (RuntimeException e) {
                outcome = new DeviceSession.Outcome(false, "storage");
            }
            DeviceSession.Outcome ready = outcome;
            locator.executors().main().execute(() -> finished(ready));
        });
    }

    private void finished(DeviceSession.Outcome outcome) {
        saving = false;
        if (!isAdded()) {
            return;
        }
        if (!outcome.ok) {
            digits.setLength(0);
            paint();
            error.setVisibility(View.VISIBLE);
            if ("digits".equals(outcome.message)) {
                error.setText(R.string.settings_pairing);
            } else if ("offline".equals(outcome.message)) {
                error.setText(R.string.settings_offline);
            } else if ("storage".equals(outcome.message) || "http".equals(outcome.message)) {
                error.setText(R.string.storage_error);
            } else {
                error.setText(outcome.message);
            }
            return;
        }
        PullWorker.schedule(requireContext());
        Fragment parent = getParentFragment();
        dismiss();
        if (parent != null && parent.getView() != null) {
            Snackbar.make(parent.getView(), R.string.settings_registered, Snackbar.LENGTH_LONG).show();
            parent.onResume();
        }
    }
}
