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

import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.data.db.entity.CashierEntity;
import com.macjim.saleskiosk.ui.common.BaseSheet;

import java.util.Collections;

/** A local cashier. The next config pull leaves local_only rows alone. */
public class CashierEditSheet extends BaseSheet {

    private EditText name;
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
        title.setText(R.string.settings_add_cashier);
        name = view.findViewById(R.id.form_one);
        name.setHint(R.string.settings_cashier_name);
        error = view.findViewById(R.id.form_error);
        view.findViewById(R.id.form_cancel).setOnClickListener(v -> dismiss());
        view.findViewById(R.id.form_save).setOnClickListener(v -> save());
    }

    private void save() {
        if (saving) {
            return;
        }
        String text = name.getText() == null ? "" : name.getText().toString().trim();
        if (text.isEmpty()) {
            error.setVisibility(View.VISIBLE);
            error.setText(R.string.settings_cashier_name);
            return;
        }
        saving = true;
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            boolean ok = true;
            try {
                CashierEntity row = new CashierEntity();
                row.cashierId = "C-L" + (locator.clock().nowManila().toInstant().toEpochMilli() % 100000L);
                row.name = text;
                row.active = true;
                row.localOnly = true;
                locator.database().configDao().upsertCashiers(Collections.singletonList(row));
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
        Fragment parent = getParentFragment();
        dismiss();
        if (parent != null) {
            parent.onResume();
        }
    }
}
