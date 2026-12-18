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
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.google.android.material.snackbar.Snackbar;
import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.core.Result;
import com.macjim.saleskiosk.data.repo.PromoSync;
import com.macjim.saleskiosk.ui.common.BaseSheet;

/** Manual add/edit for a store promo (offline / testing fallback). */
public class PromoManualSheet extends BaseSheet {

    private static final String ARG_CODE = "code";
    private static final String ARG_NAME = "name";
    private static final String ARG_ROLE = "role";
    private static final String ARG_EDIT = "edit";

    public static PromoManualSheet create() {
        return create(null, null, PromoSync.MEMBER, false);
    }

    public static PromoManualSheet create(String code, String name, String role, boolean editing) {
        PromoManualSheet sheet = new PromoManualSheet();
        Bundle args = new Bundle();
        args.putString(ARG_CODE, code);
        args.putString(ARG_NAME, name);
        args.putString(ARG_ROLE, role);
        args.putBoolean(ARG_EDIT, editing);
        sheet.setArguments(args);
        return sheet;
    }

    private EditText name;
    private EditText code;
    private EditText role;
    private TextView error;
    private boolean editing;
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
        Bundle args = getArguments();
        editing = args != null && args.getBoolean(ARG_EDIT, false);
        TextView title = view.findViewById(R.id.form_title);
        title.setText(editing ? R.string.settings_edit_promo : R.string.settings_add_promo);
        name = view.findViewById(R.id.form_one);
        code = view.findViewById(R.id.form_two);
        role = view.findViewById(R.id.form_three);
        code.setVisibility(View.VISIBLE);
        role.setVisibility(View.VISIBLE);
        name.setHint(R.string.settings_promo_name);
        code.setHint(R.string.settings_promo_code);
        role.setHint(R.string.settings_promo_role);
        name.setText(args == null ? "" : args.getString(ARG_NAME, ""));
        code.setText(args == null ? "" : args.getString(ARG_CODE, ""));
        role.setText(args == null ? PromoSync.MEMBER : args.getString(ARG_ROLE, PromoSync.MEMBER));
        if (editing) {
            code.setEnabled(false);
        }
        error = view.findViewById(R.id.form_error);
        view.findViewById(R.id.form_cancel).setOnClickListener(v -> dismiss());
        view.findViewById(R.id.form_save).setOnClickListener(v -> save());
    }

    private void save() {
        if (saving) {
            return;
        }
        saving = true;
        String promoCode = text(code);
        String promoName = text(name);
        String promoRole = text(role);
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            Result<Void> result;
            try {
                result = locator.promos().saveManual(promoCode, promoName, promoRole, !editing);
            } catch (RuntimeException e) {
                result = Result.fail("storage");
            }
            Result<Void> ready = result;
            locator.executors().main().execute(() -> finished(ready));
        });
    }

    private void finished(Result<Void> result) {
        saving = false;
        if (!isAdded()) {
            return;
        }
        if (result == null || !result.isOk()) {
            error.setVisibility(View.VISIBLE);
            error.setText(problemText(result == null ? "storage" : result.error));
            return;
        }
        Fragment parent = getParentFragment();
        dismiss();
        if (parent != null) {
            parent.onResume();
        }
    }

    static void confirmDelete(Fragment host, String promoCode, Runnable after) {
        if (host == null || host.getContext() == null || promoCode == null || promoCode.isEmpty()) {
            return;
        }
        new AlertDialog.Builder(host.requireContext())
                .setMessage(R.string.settings_delete_promo)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) -> {
                    ServiceLocator locator = ServiceLocator.get();
                    locator.executors().diskIO().execute(() -> {
                        Result<Void> result;
                        try {
                            result = locator.promos().deleteManual(promoCode);
                        } catch (RuntimeException e) {
                            result = Result.fail("storage");
                        }
                        Result<Void> ready = result;
                        locator.executors().main().execute(() -> {
                            if (after != null) {
                                after.run();
                            }
                            if (host.isAdded() && host.getView() != null && ready != null && !ready.isOk()) {
                                Snackbar.make(host.getView(), problemTextStatic(host, ready.error),
                                        Snackbar.LENGTH_LONG).show();
                            }
                        });
                    });
                })
                .show();
    }

    private String problemText(String problem) {
        return problemTextStatic(this, problem);
    }

    private static String problemTextStatic(Fragment host, String problem) {
        if ("duplicate".equals(problem)) {
            return host.getString(R.string.err_promo_taken);
        }
        if ("length".equals(problem)) {
            return host.getString(R.string.err_promo_code_len);
        }
        if ("cap".equals(problem)) {
            return host.getString(R.string.settings_promo_cap);
        }
        if ("role".equals(problem)) {
            return host.getString(R.string.err_promo_role);
        }
        if ("empty".equals(problem)) {
            return host.getString(R.string.err_promo_name);
        }
        if ("lines".equals(problem)) {
            return host.getString(R.string.settings_promo_has_lines);
        }
        return host.getString(R.string.storage_error);
    }

    private static String text(EditText field) {
        return field.getText() == null ? "" : field.getText().toString().trim();
    }
}
