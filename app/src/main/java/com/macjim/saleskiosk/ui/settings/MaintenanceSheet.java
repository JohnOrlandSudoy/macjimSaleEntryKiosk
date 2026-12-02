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

import com.macjim.saleskiosk.KioskActivity;
import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.data.db.entity.SettingEntity;
import com.macjim.saleskiosk.ui.common.BaseSheet;

/** Dim and lock seconds. Dim must be shorter than the return to the PIN. */
public class MaintenanceSheet extends BaseSheet {

    private static final String ARG_DIM = "dim";
    private static final String ARG_LOCK = "lock";

    public static MaintenanceSheet create(int dimSec, int lockSec) {
        MaintenanceSheet sheet = new MaintenanceSheet();
        Bundle args = new Bundle();
        args.putInt(ARG_DIM, dimSec);
        args.putInt(ARG_LOCK, lockSec);
        sheet.setArguments(args);
        return sheet;
    }

    private EditText dim;
    private EditText lock;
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
        TextView title = view.findViewById(R.id.form_title);
        title.setText(R.string.settings_idle);
        dim = view.findViewById(R.id.form_one);
        lock = view.findViewById(R.id.form_two);
        lock.setVisibility(View.VISIBLE);
        dim.setHint(R.string.settings_dim);
        lock.setHint(R.string.settings_lock_after);
        dim.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        lock.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        Bundle args = getArguments();
        dim.setText(args == null ? "60" : Integer.toString(args.getInt(ARG_DIM, 60)));
        lock.setText(args == null ? "300" : Integer.toString(args.getInt(ARG_LOCK, 300)));
        error = view.findViewById(R.id.form_error);
        view.findViewById(R.id.form_cancel).setOnClickListener(v -> dismiss());
        view.findViewById(R.id.form_save).setOnClickListener(v -> save());
    }

    private void save() {
        if (saving) {
            return;
        }
        int dimSec = number(dim);
        int lockSec = number(lock);
        String problem = SettingsRules.idle(dimSec, lockSec);
        if (problem != null) {
            error.setVisibility(View.VISIBLE);
            error.setText("order".equals(problem) ? R.string.settings_idle_order : R.string.settings_idle_range);
            return;
        }
        saving = true;
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            boolean ok = true;
            try {
                locator.database().settingDao().put(new SettingEntity(SettingKeys.DIM_AFTER_SEC, Integer.toString(dimSec)));
                locator.database().settingDao().put(new SettingEntity(SettingKeys.LOCK_AFTER_SEC, Integer.toString(lockSec)));
            } catch (RuntimeException e) {
                ok = false;
            }
            boolean ready = ok;
            locator.executors().main().execute(() -> finished(ready));
        });
    }

    private void finished(boolean ok) {
        saving = false;
        if (!isAdded()) {
            return;
        }
        if (!ok) {
            error.setVisibility(View.VISIBLE);
            error.setText(R.string.storage_error);
            return;
        }
        if (getActivity() instanceof KioskActivity) {
            ((KioskActivity) getActivity()).reloadIdle();
        }
        Fragment parent = getParentFragment();
        dismiss();
        if (parent != null) {
            parent.onResume();
        }
    }

    private static int number(EditText field) {
        try {
            return Integer.parseInt(field.getText() == null ? "" : field.getText().toString().trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
