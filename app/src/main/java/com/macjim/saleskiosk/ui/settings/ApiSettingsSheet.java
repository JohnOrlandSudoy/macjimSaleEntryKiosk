package com.macjim.saleskiosk.ui.settings;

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
import com.macjim.saleskiosk.BuildConfig;
import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.data.api.DeviceTokenStore;
import com.macjim.saleskiosk.data.repo.DeviceSession;
import com.macjim.saleskiosk.ui.common.BaseSheet;

/** Base URL, or Joy's test token. The token is stored and never shown in full again. */
public class ApiSettingsSheet extends BaseSheet {

    private static final String ARG_PASTE = "paste";

    public static ApiSettingsSheet url() {
        return new ApiSettingsSheet();
    }

    public static ApiSettingsSheet paste() {
        ApiSettingsSheet sheet = new ApiSettingsSheet();
        Bundle args = new Bundle();
        args.putBoolean(ARG_PASTE, true);
        sheet.setArguments(args);
        return sheet;
    }

    private EditText field;
    private TextView error;
    private boolean saving;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_text_form, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (getDialog() != null && getDialog().getWindow() != null) {
            getDialog().getWindow().setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                            | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        boolean paste = getArguments() != null && getArguments().getBoolean(ARG_PASTE);
        TextView title = view.findViewById(R.id.form_title);
        title.setText(paste ? R.string.settings_paste : R.string.settings_base_url);
        field = view.findViewById(R.id.form_one);
        field.setHint(paste ? R.string.settings_paste_hint : R.string.settings_base_url);
        error = view.findViewById(R.id.form_error);
        view.findViewById(R.id.form_cancel).setOnClickListener(v -> dismiss());
        view.findViewById(R.id.form_save).setOnClickListener(v -> save(paste));
    }

    private void save(boolean paste) {
        if (saving) {
            return;
        }
        saving = true;
        String raw = field.getText() == null ? "" : field.getText().toString();
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            DeviceSession.Outcome outcome;
            try {
                if (paste) {
                    outcome = DeviceSession.paste(locator.database(), new DeviceTokenStore(locator.appContext()), raw);
                } else {
                    outcome = DeviceSession.saveUrl(locator.database(), raw, !BuildConfig.USE_MOCK_API);
                }
            } catch (RuntimeException e) {
                outcome = new DeviceSession.Outcome(false, "storage");
            }
            DeviceSession.Outcome ready = outcome;
            locator.executors().main().execute(() -> finished(ready, paste));
        });
    }

    private void finished(DeviceSession.Outcome outcome, boolean paste) {
        saving = false;
        if (!isAdded()) {
            return;
        }
        if (!outcome.ok) {
            error.setVisibility(View.VISIBLE);
            error.setText("https".equals(outcome.message) ? R.string.settings_https
                    : "empty".equals(outcome.message) ? R.string.settings_paste_hint : R.string.storage_error);
            return;
        }
        if (!paste) {
            ServiceLocator.get().resetApi();
        }
        Fragment parent = getParentFragment();
        dismiss();
        if (parent != null && parent.getView() != null) {
            Snackbar.make(parent.getView(), paste ? R.string.settings_pasted : R.string.save, Snackbar.LENGTH_LONG).show();
            parent.onResume();
        }
    }
}
