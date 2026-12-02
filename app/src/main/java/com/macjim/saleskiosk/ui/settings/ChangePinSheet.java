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
import com.macjim.saleskiosk.data.repo.DeviceSession;
import com.macjim.saleskiosk.ui.common.BaseSheet;
import com.macjim.saleskiosk.ui.common.NumPadView;

/** Old PIN, new PIN, confirm. The system PIN and the master PIN cannot match. */
public class ChangePinSheet extends BaseSheet {

    private static final String ARG_SYSTEM = "system";

    public static ChangePinSheet create(boolean system) {
        ChangePinSheet sheet = new ChangePinSheet();
        Bundle args = new Bundle();
        args.putBoolean(ARG_SYSTEM, system);
        sheet.setArguments(args);
        return sheet;
    }

    private final StringBuilder digits = new StringBuilder();
    private String oldPin = "";
    private String nextPin = "";
    private int stage;
    private TextView title;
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
        title = view.findViewById(R.id.digits_title);
        value = view.findViewById(R.id.digits_value);
        error = view.findViewById(R.id.digits_error);
        NumPadView pad = view.findViewById(R.id.digits_pad);
        pad.setListener(new NumPadView.Listener() {
            @Override
            public void onDigit(char digit) {
                if (saving || digits.length() >= 4) {
                    return;
                }
                digits.append(digit);
                paint();
                if (digits.length() == 4) {
                    advance();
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
        showStage();
    }

    private void advance() {
        if (stage == 0) {
            oldPin = digits.toString();
            digits.setLength(0);
            stage = 1;
            showStage();
            return;
        }
        if (stage == 1) {
            nextPin = digits.toString();
            digits.setLength(0);
            stage = 2;
            showStage();
            return;
        }
        saving = true;
        String confirm = digits.toString();
        boolean system = getArguments() == null || getArguments().getBoolean(ARG_SYSTEM, true);
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            String problem;
            try {
                long now = locator.clock().nowManila().toInstant().toEpochMilli();
                problem = DeviceSession.changePin(locator.database(), system, oldPin, nextPin, confirm, now);
            } catch (RuntimeException e) {
                problem = "storage";
            }
            String ready = problem;
            locator.executors().main().execute(() -> finished(ready));
        });
    }

    private void finished(String problem) {
        saving = false;
        if (!isAdded()) {
            return;
        }
        if (problem != null) {
            digits.setLength(0);
            stage = 0;
            oldPin = "";
            nextPin = "";
            showStage();
            error.setVisibility(View.VISIBLE);
            if ("mismatch".equals(problem)) {
                error.setText(R.string.settings_pin_mismatch);
            } else if ("wrong".equals(problem)) {
                error.setText(R.string.settings_pin_wrong);
            } else if ("same".equals(problem)) {
                error.setText(R.string.settings_pin_same);
            } else if ("digits".equals(problem)) {
                error.setText(R.string.settings_pin_digits);
            } else {
                error.setText(R.string.storage_error);
            }
            return;
        }
        Fragment parent = getParentFragment();
        dismiss();
        if (parent != null && parent.getView() != null) {
            Snackbar.make(parent.getView(), R.string.settings_pin_saved, Snackbar.LENGTH_LONG).show();
            parent.onResume();
        }
    }

    private void showStage() {
        int label = R.string.settings_pin_old;
        if (stage == 1) {
            label = R.string.settings_pin_new;
        } else if (stage == 2) {
            label = R.string.settings_pin_confirm;
        }
        title.setText(label);
        paint();
    }

    private void paint() {
        StringBuilder dots = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            dots.append('•');
        }
        value.setText(dots.toString());
    }
}
