package com.macjim.saleskiosk.ui.settings;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.macjim.saleskiosk.BuildConfig;
import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.data.LockedException;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.PromoDayWithTotals;
import com.macjim.saleskiosk.data.db.entity.BrandEntity;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;
import com.macjim.saleskiosk.data.db.entity.StoreConfigEntity;
import com.macjim.saleskiosk.ui.common.BaseSheet;
import com.macjim.saleskiosk.ui.dsr.DsrFragment;
import com.macjim.saleskiosk.ui.settings.PromoPick.Choice;
import com.macjim.saleskiosk.ui.settings.PromoPick.DayMark;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Pick an active promo that is not already on this date, and pin an empty OPEN card. */
public class PromoEditSheet extends BaseSheet {

    private static final String ARG_DATE = "date";

    public static PromoEditSheet create(String date) {
        PromoEditSheet sheet = new PromoEditSheet();
        Bundle args = new Bundle();
        args.putString(ARG_DATE, date);
        sheet.setArguments(args);
        return sheet;
    }

    private String date = "";
    private String role = "MEMBER";
    private String brand = "";
    private boolean saving;
    private final List<BrandEntity> brands = new ArrayList<>();
    private final Set<String> usedCodes = new HashSet<>();
    private int nextSort = 1;
    private LinearLayout rows;
    private TextView empty;
    private TextView formError;
    private EditText nameField;
    private EditText codeField;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_promo_edit, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Bundle args = getArguments();
        date = args == null ? "" : args.getString(ARG_DATE, "");
        rows = view.findViewById(R.id.promo_rows);
        empty = view.findViewById(R.id.promo_empty);
        formError = view.findViewById(R.id.promo_form_error);
        nameField = view.findViewById(R.id.promo_name);
        codeField = view.findViewById(R.id.promo_code_input);
        TextView brandView = view.findViewById(R.id.promo_brand);
        View form = view.findViewById(R.id.promo_form);
        View create = view.findViewById(R.id.promo_new);
        create.setVisibility(BuildConfig.USE_MOCK_API ? View.VISIBLE : View.GONE);
        create.setOnClickListener(v -> form.setVisibility(View.VISIBLE));
        view.findViewById(R.id.promo_cancel).setOnClickListener(v -> dismiss());
        view.findViewById(R.id.role_head).setOnClickListener(v -> selectRole(view, "HEAD"));
        view.findViewById(R.id.role_member).setOnClickListener(v -> selectRole(view, "MEMBER"));
        view.findViewById(R.id.role_reliever).setOnClickListener(v -> selectRole(view, "RELIEVER"));
        brandView.setOnClickListener(v -> pickBrand(brandView));
        view.findViewById(R.id.promo_create).setOnClickListener(v -> createLocal());
        selectRole(view, "MEMBER");
        load();
    }

    private void load() {
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            List<Choice> choices;
            List<BrandEntity> brandRows;
            Set<String> codes;
            int sort;
            try {
                AppDatabase db = locator.database();
                List<PromoEntity> promos = db.configDao().promos();
                Map<String, DayMark> marks = new HashMap<>();
                List<PromoDayWithTotals> dayRows = db.promoDayDao().listDay(date);
                if (dayRows != null) {
                    for (PromoDayWithTotals row : dayRows) {
                        if (row.day == null) {
                            continue;
                        }
                        marks.put(row.day.promoCode, new DayMark(
                                row.day.pinned, row.day.dayOff, row.lineCount, row.day.status));
                    }
                }
                choices = PromoPick.available(promos, marks);
                brandRows = db.configDao().brands();
                codes = new HashSet<>();
                sort = 1;
                if (promos != null) {
                    for (PromoEntity promo : promos) {
                        if (promo.promoCode != null) {
                            codes.add(promo.promoCode);
                        }
                        if (promo.sortOrder >= sort) {
                            sort = promo.sortOrder + 1;
                        }
                    }
                }
            } catch (RuntimeException e) {
                choices = null;
                brandRows = null;
                codes = null;
                sort = 1;
            }
            List<Choice> ready = choices;
            List<BrandEntity> readyBrands = brandRows;
            Set<String> readyCodes = codes;
            int readySort = sort;
            locator.executors().main().execute(() -> {
                if (!isAdded()) {
                    return;
                }
                if (ready == null) {
                    finish(getString(R.string.storage_error));
                    return;
                }
                brands.clear();
                if (readyBrands != null) {
                    brands.addAll(readyBrands);
                }
                usedCodes.clear();
                if (readyCodes != null) {
                    usedCodes.addAll(readyCodes);
                }
                nextSort = readySort;
                if (!brands.isEmpty() && brand.isEmpty()) {
                    brand = brands.get(0).brandCode;
                    ((TextView) requireView().findViewById(R.id.promo_brand)).setText(brandLabel(brand));
                }
                showChoices(ready);
            });
        });
    }

    private void showChoices(List<Choice> choices) {
        rows.removeAllViews();
        empty.setVisibility(choices.isEmpty() ? View.VISIBLE : View.GONE);
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (Choice choice : choices) {
            View row = inflater.inflate(R.layout.item_store_row, rows, false);
            TextView title = row.findViewById(R.id.store_row_code);
            TextView detail = row.findViewById(R.id.store_row_name);
            title.setText(choice.name);
            detail.setText(getString(R.string.promo_pick_detail, choice.code, choice.role));
            row.setOnClickListener(v -> pin(choice.code, choice.name, false));
            rows.addView(row);
        }
    }

    private void createLocal() {
        if (!BuildConfig.USE_MOCK_API || saving) {
            return;
        }
        String code = PromoPick.normalizeCode(codeField.getText().toString());
        String name = nameField.getText().toString().trim();
        String problem = PromoPick.validateNew(code, name, role, brand, !brands.isEmpty(),
                usedCodes.contains(code));
        if (problem != null) {
            formError.setText(errorText(problem));
            formError.setVisibility(View.VISIBLE);
            return;
        }
        formError.setVisibility(View.GONE);
        pin(code, name, true);
    }

    private void pin(String code, String displayName, boolean create) {
        if (saving) {
            return;
        }
        saving = true;
        String chosenRole = role;
        String chosenBrand = brand;
        int sort = nextSort;
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            String failure = null;
            try {
                AppDatabase db = locator.database();
                StoreConfigEntity store = db.configDao().getStore();
                int past = store == null ? 0 : store.editablePastDays;
                LocalDate today = BusinessDates.todayManila(locator.clock());
                LocalDate business = date.isEmpty() ? null : LocalDate.parse(date);
                if (PromoPick.dateBlock(business, today, past) != null) {
                    failure = "date";
                } else {
                    long now = locator.clock().nowManila().toInstant().toEpochMilli();
                    db.runInTransaction(() -> {
                        if (create) {
                            db.configDao().upsertPromos(java.util.Collections.singletonList(
                                    PromoPick.localPromo(code, displayName, chosenRole, chosenBrand, sort)));
                        }
                        PromoDayEntity existing = db.promoDayDao().get(date, code);
                        db.promoDayDao().upsert(PromoPick.pinnedDay(existing, date, code, now));
                    });
                }
            } catch (LockedException e) {
                failure = "locked";
            } catch (RuntimeException e) {
                failure = "storage";
            }
            String problem = failure;
            locator.executors().main().execute(() -> {
                saving = false;
                if (!isAdded()) {
                    return;
                }
                if (problem != null) {
                    String text = errorText(problem);
                    formError.setText(text);
                    formError.setVisibility(View.VISIBLE);
                    empty.setText(text);
                    empty.setVisibility(View.VISIBLE);
                    return;
                }
                finish(getString(R.string.promo_added, displayName));
            });
        });
    }

    private void selectRole(View root, String chosen) {
        role = chosen;
        paintRole(root.findViewById(R.id.role_head), "HEAD".equals(chosen));
        paintRole(root.findViewById(R.id.role_member), "MEMBER".equals(chosen));
        paintRole(root.findViewById(R.id.role_reliever), "RELIEVER".equals(chosen));
    }

    private void paintRole(TextView view, boolean selected) {
        view.setBackgroundResource(selected ? R.drawable.bg_field_on : R.drawable.bg_card);
        view.setTextColor(view.getContext().getColor(selected ? R.color.primary_blue : R.color.text_primary));
    }

    private void pickBrand(TextView brandView) {
        if (brands.isEmpty()) {
            return;
        }
        String[] labels = new String[brands.size()];
        for (int i = 0; i < brands.size(); i++) {
            labels[i] = brandLabel(brands.get(i).brandCode);
        }
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.brand)
                .setItems(labels, (dialog, which) -> {
                    brand = brands.get(which).brandCode;
                    brandView.setText(labels[which]);
                })
                .show();
    }

    private String brandLabel(String code) {
        for (BrandEntity row : brands) {
            if (code.equals(row.brandCode)) {
                return row.name == null || row.name.isEmpty() ? row.brandCode : row.name;
            }
        }
        return code;
    }

    private String errorText(String problem) {
        if ("name".equals(problem)) {
            return getString(R.string.err_promo_name);
        }
        if ("code".equals(problem)) {
            return getString(R.string.err_promo_code);
        }
        if ("taken".equals(problem)) {
            return getString(R.string.err_promo_taken);
        }
        if ("role".equals(problem)) {
            return getString(R.string.err_promo_role);
        }
        if ("brand".equals(problem)) {
            return getString(R.string.err_promo_brand);
        }
        if ("date".equals(problem)) {
            return getString(R.string.date_view_only);
        }
        if ("locked".equals(problem)) {
            return getString(R.string.promo_locked_edit);
        }
        return getString(R.string.storage_error);
    }

    private void finish(String message) {
        Fragment parent = getParentFragment();
        dismiss();
        if (parent instanceof DsrFragment) {
            ((DsrFragment) parent).onLinesChanged(message);
        }
    }
}
