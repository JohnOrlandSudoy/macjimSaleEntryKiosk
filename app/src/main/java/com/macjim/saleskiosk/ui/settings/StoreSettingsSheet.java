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

import com.macjim.saleskiosk.BuildConfig;
import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;
import com.macjim.saleskiosk.ui.common.BaseSheet;

/** Store name, code, and location. Locked on a live device after Joy login. */
public class StoreSettingsSheet extends BaseSheet {

    private static final String ARG_NAME = "name";
    private static final String ARG_CODE = "code";
    private static final String ARG_LOCATION = "location";

    public static StoreSettingsSheet create(String name, String code, String location) {
        StoreSettingsSheet sheet = new StoreSettingsSheet();
        Bundle args = new Bundle();
        args.putString(ARG_NAME, name);
        args.putString(ARG_CODE, code);
        args.putString(ARG_LOCATION, location);
        sheet.setArguments(args);
        return sheet;
    }

    private EditText name;
    private EditText code;
    private EditText location;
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
        title.setText(R.string.settings_store);
        name = view.findViewById(R.id.form_one);
        code = view.findViewById(R.id.form_two);
        location = view.findViewById(R.id.form_three);
        code.setVisibility(View.VISIBLE);
        location.setVisibility(View.VISIBLE);
        name.setHint(R.string.settings_store_name);
        code.setHint(R.string.settings_store_code);
        location.setHint(R.string.settings_store_location);
        Bundle args = getArguments();
        name.setText(args == null ? "" : args.getString(ARG_NAME, ""));
        code.setText(args == null ? "" : args.getString(ARG_CODE, ""));
        location.setText(args == null ? "" : args.getString(ARG_LOCATION, ""));
        error = view.findViewById(R.id.form_error);
        view.findViewById(R.id.form_cancel).setOnClickListener(v -> dismiss());
        view.findViewById(R.id.form_save).setOnClickListener(v -> save());
    }

    private void save() {
        if (saving) {
            return;
        }
        String storeCode = text(code);
        if (storeCode.isEmpty()) {
            error.setVisibility(View.VISIBLE);
            error.setText(R.string.settings_store_code);
            return;
        }
        saving = true;
        String storeName = text(name);
        String storeLocation = text(location);
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            String problem = null;
            try {
                boolean registered = BuildConfig.USE_MOCK_API
                        || !locator.accessTokens().getToken().isEmpty();
                if (!SettingsRules.storeEditable(BuildConfig.USE_MOCK_API, registered)) {
                    problem = "locked";
                } else {
                    StoreConfigEntity row = locator.database().configDao().getStore();
                    if (row == null) {
                        row = new StoreConfigEntity();
                    }
                    row.storeName = storeName;
                    row.storeCode = storeCode;
                    row.storeLocation = storeLocation;
                    locator.database().configDao().upsertStore(row);
                    try {
                        locator.promos().syncPromos(storeCode);
                    } catch (RuntimeException ignored) {
                        // Quiet sync; Settings can retry manually.
                    }
                }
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

    private static String text(EditText field) {
        return field.getText() == null ? "" : field.getText().toString().trim();
    }
}
