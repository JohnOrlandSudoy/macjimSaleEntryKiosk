package com.macjim.saleskiosk.ui.dsr;

import android.app.Dialog;
import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.core.Limits;
import com.macjim.saleskiosk.core.LineCalculator;
import com.macjim.saleskiosk.core.Money;
import com.macjim.saleskiosk.data.db.entity.BrandEntity;
import com.macjim.saleskiosk.data.db.entity.CategoryEntity;
import com.macjim.saleskiosk.data.db.entity.ItemEntity;
import com.macjim.saleskiosk.ui.common.NumPadView;
import com.macjim.saleskiosk.ui.dsr.LineForm.Gate;

import java.util.List;

/** Shared fields for Add item and Edit item. Numbers use the in-app pad. */
final class LineSheetController {

    interface Listener {
        void onChanged();

        void onSearch();

        void onDone();

        void onCancel();

        void onDelete();
    }

    private enum Pad {
        NONE, PRICE, QTY
    }

    private final View root;
    private final Listener listener;
    private LineForm form;
    private LineContext context;
    private boolean readOnly;
    private boolean rendering;
    private Pad padTarget = Pad.NONE;

    private final TextView title;
    private final TextView viewOnly;
    private final EditText barcode;
    private final EditText search;
    private final LinearLayout suggestions;
    private final TextView noMatch;
    private final TextView unknown;
    private final EditText stock;
    private final TextView brand;
    private final TextView category;
    private final EditText categoryOther;
    private final TextView systemPrice;
    private final TextView price;
    private final TextView qty;
    private final LinearLayout discounts;
    private final TextView total;
    private final TextView oldCustomer;
    private final TextView newCustomer;
    private final EditText profile;
    private final TextView gateError;
    private final NumPadView pad;
    private final TextView summary;
    private final View delete;
    private final View done;

    LineSheetController(View root, Listener listener) {
        this.root = root;
        this.listener = listener;
        title = root.findViewById(R.id.line_title);
        viewOnly = root.findViewById(R.id.line_view_only);
        barcode = root.findViewById(R.id.line_barcode);
        search = root.findViewById(R.id.line_search);
        suggestions = root.findViewById(R.id.line_suggestions);
        noMatch = root.findViewById(R.id.line_no_match);
        unknown = root.findViewById(R.id.line_unknown);
        stock = root.findViewById(R.id.line_stock);
        brand = root.findViewById(R.id.line_brand);
        category = root.findViewById(R.id.line_category);
        categoryOther = root.findViewById(R.id.line_category_other);
        systemPrice = root.findViewById(R.id.line_system_price);
        price = root.findViewById(R.id.line_price);
        qty = root.findViewById(R.id.line_qty);
        discounts = root.findViewById(R.id.line_discounts);
        total = root.findViewById(R.id.line_total);
        oldCustomer = root.findViewById(R.id.line_old);
        newCustomer = root.findViewById(R.id.line_new);
        profile = root.findViewById(R.id.line_profile);
        gateError = root.findViewById(R.id.line_gate);
        pad = root.findViewById(R.id.line_pad);
        summary = root.findViewById(R.id.line_summary);
        delete = root.findViewById(R.id.line_delete);
        done = root.findViewById(R.id.line_done);
        barcode.setShowSoftInputOnFocus(false);
        watch(barcode, () -> form.barcode = barcode.getText().toString(), true);
        watch(search, null, true);
        watch(stock, () -> form.stockNo = stock.getText().toString(), false);
        watch(categoryOther, () -> form.categoryText = categoryOther.getText().toString(), false);
        watch(profile, () -> form.customerProfile = profile.getText().toString(), false);
        barcode.setOnClickListener(v -> {
            barcode.setShowSoftInputOnFocus(true);
            barcode.requestFocus();
            showKeyboard(barcode);
        });
        brand.setOnClickListener(v -> pickBrand());
        category.setOnClickListener(v -> pickCategory());
        price.setOnClickListener(v -> selectPad(Pad.PRICE));
        qty.setOnClickListener(v -> {
            if (form != null && form.scanned()) {
                return;
            }
            selectPad(Pad.QTY);
        });
        oldCustomer.setOnClickListener(v -> chooseCustomer("OLD"));
        newCustomer.setOnClickListener(v -> chooseCustomer("NEW"));
        root.findViewById(R.id.line_cancel).setOnClickListener(v -> listener.onCancel());
        delete.setOnClickListener(v -> listener.onDelete());
        done.setOnClickListener(v -> listener.onDone());
        pad.setListener(new NumPadView.Listener() {
            @Override
            public void onDigit(char digit) {
                if (form == null || readOnly) {
                    return;
                }
                if (padTarget == Pad.PRICE) {
                    form.price.digit(digit);
                } else if (padTarget == Pad.QTY && !form.scanned()) {
                    form.qty.digit(digit);
                } else {
                    return;
                }
                paintNumbers();
                listener.onChanged();
            }

            @Override
            public void onClear() {
                if (form == null || readOnly) {
                    return;
                }
                if (padTarget == Pad.PRICE) {
                    form.price.clear();
                } else if (padTarget == Pad.QTY && !form.scanned()) {
                    form.qty.clear();
                } else {
                    return;
                }
                paintNumbers();
                listener.onChanged();
            }

            @Override
            public void onBackspace() {
                if (form == null || readOnly) {
                    return;
                }
                if (padTarget == Pad.PRICE) {
                    form.price.backspace();
                } else if (padTarget == Pad.QTY && !form.scanned()) {
                    form.qty.backspace();
                } else {
                    return;
                }
                paintNumbers();
                listener.onChanged();
            }
        });
    }

    static void prepareWindow(Dialog dialog) {
        if (dialog != null && dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                            | WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        }
    }

    void bind(LineForm form, LineContext context, boolean readOnly, boolean showDelete) {
        this.form = form;
        this.context = context;
        this.readOnly = readOnly;
        rendering = true;
        barcode.setText(form.barcode);
        stock.setText(form.stockNo);
        categoryOther.setText(form.categoryText);
        profile.setText(form.customerProfile);
        rendering = false;
        barcode.setEnabled(!readOnly);
        search.setEnabled(!readOnly);
        stock.setEnabled(!readOnly);
        categoryOther.setEnabled(!readOnly);
        profile.setEnabled(!readOnly);
        brand.setEnabled(!readOnly);
        category.setEnabled(!readOnly);
        oldCustomer.setEnabled(!readOnly);
        newCustomer.setEnabled(!readOnly);
        done.setVisibility(readOnly ? View.GONE : View.VISIBLE);
        delete.setVisibility(!readOnly && showDelete ? View.VISIBLE : View.GONE);
        viewOnly.setVisibility(readOnly ? View.VISIBLE : View.GONE);
        if (readOnly || form.scanned()) {
            pad.setVisibility(View.GONE);
            padTarget = Pad.NONE;
        }
        buildDiscounts();
        paintChoices();
        paintNumbers();
        clearErrors();
    }

    LineForm form() {
        return form;
    }

    String barcodeText() {
        return barcode.getText().toString();
    }

    String searchText() {
        return search.getText().toString();
    }

    void setTitle(String text) {
        title.setText(text);
    }

    /** Barcode and qty only. Stock, price, and customer stay as they are. */
    void showScanned(String code) {
        if (form == null) {
            return;
        }
        form.entryMethod = "SCAN";
        form.barcode = code == null ? "" : code;
        form.qty.setValue(1);
        rendering = true;
        barcode.setText(form.barcode);
        rendering = false;
        barcode.setEnabled(!readOnly);
        barcode.setShowSoftInputOnFocus(false);
        pad.setVisibility(View.GONE);
        padTarget = Pad.NONE;
        paintNumbers();
        focusBarcode();
    }

    void rebind() {
        if (form == null || context == null) {
            return;
        }
        bind(form, context, readOnly, false);
    }

    void focusBarcode() {
        barcode.requestFocus();
    }

    void showSuggestions(List<ItemEntity> items) {
        suggestions.removeAllViews();
        if (items == null || items.isEmpty() || context == null) {
            return;
        }
        LayoutInflater inflater = LayoutInflater.from(root.getContext());
        for (ItemEntity item : items) {
            View row = inflater.inflate(R.layout.item_suggestion, suggestions, false);
            TextView stockView = row.findViewById(R.id.suggestion_stock);
            TextView nameView = row.findViewById(R.id.suggestion_name);
            TextView priceView = row.findViewById(R.id.suggestion_price);
            String stockNo = item.stockNo == null || item.stockNo.isEmpty() ? item.barcode : item.stockNo;
            stockView.setText(stockNo);
            nameView.setText(item.name == null ? "" : item.name);
            priceView.setText(Money.toDisplay(item.systemPriceCents));
            row.setOnClickListener(v -> apply(item));
            suggestions.addView(row);
        }
    }

    void showLookup(boolean noMatch, boolean unknownHint) {
        noMatchView(noMatch);
        unknown.setVisibility(unknownHint ? View.VISIBLE : View.GONE);
    }

    void showErrors(List<String> errors, Gate gate) {
        boolean any = errors != null && !errors.isEmpty();
        flag(R.id.err_barcode, any && errors.contains(LineForm.ERR_BARCODE));
        flag(R.id.err_stock, any && errors.contains(LineForm.ERR_STOCK));
        flag(R.id.err_brand, any && errors.contains(LineForm.ERR_BRAND));
        flag(R.id.err_category, any && errors.contains(LineForm.ERR_CATEGORY));
        flag(R.id.err_price, any && errors.contains(LineForm.ERR_PRICE));
        flag(R.id.err_qty, any && errors.contains(LineForm.ERR_QTY));
        flag(R.id.err_customer, any && errors.contains(LineForm.ERR_CUSTOMER));
        flag(R.id.err_profile, any && errors.contains(LineForm.ERR_PROFILE));
        String block = gateMessage(errors, gate);
        gateError.setText(block);
        gateError.setVisibility(block.isEmpty() ? View.GONE : View.VISIBLE);
    }

    void setSaving(boolean saving) {
        done.setEnabled(!saving);
        delete.setEnabled(!saving);
    }

    private void apply(ItemEntity item) {
        if (form == null || readOnly || context == null) {
            return;
        }
        String code = item.categoryCode == null ? "" : item.categoryCode;
        form.applyItem(item.itemId, item.stockNo, item.name, item.brandCode, code,
                context.categoryName(code), item.systemPriceCents);
        rendering = true;
        stock.setText(form.stockNo);
        rendering = false;
        hideKeyboard();
        paintChoices();
        paintNumbers();
        listener.onChanged();
    }

    private void watch(EditText field, Runnable assign, boolean searchField) {
        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (rendering || form == null) {
                    return;
                }
                if (assign != null) {
                    assign.run();
                    listener.onChanged();
                }
                if (searchField) {
                    listener.onSearch();
                }
            }
        });
    }

    private void pickBrand() {
        if (readOnly || context == null) {
            return;
        }
        List<BrandEntity> brands = context.brands;
        if (brands.isEmpty()) {
            return;
        }
        String[] labels = new String[brands.size()];
        for (int i = 0; i < brands.size(); i++) {
            BrandEntity brandRow = brands.get(i);
            labels[i] = brandRow.name == null || brandRow.name.isEmpty() ? brandRow.brandCode : brandRow.name;
        }
        new AlertDialog.Builder(root.getContext())
                .setTitle(R.string.brand)
                .setItems(labels, (dialog, which) -> {
                    form.brandCode = brands.get(which).brandCode;
                    paintChoices();
                    listener.onChanged();
                })
                .show();
    }

    private void pickCategory() {
        if (readOnly || context == null) {
            return;
        }
        List<CategoryEntity> categories = context.categories;
        String[] labels = new String[categories.size() + 1];
        for (int i = 0; i < categories.size(); i++) {
            labels[i] = categories.get(i).name;
        }
        labels[categories.size()] = root.getContext().getString(R.string.category_other);
        new AlertDialog.Builder(root.getContext())
                .setTitle(R.string.category)
                .setItems(labels, (dialog, which) -> {
                    if (which == categories.size()) {
                        form.otherCategory = true;
                        form.categoryCode = "";
                        form.categoryName = "";
                    } else {
                        CategoryEntity chosen = categories.get(which);
                        form.otherCategory = false;
                        form.categoryCode = chosen.categoryCode;
                        form.categoryName = chosen.name == null ? "" : chosen.name;
                        form.categoryText = "";
                    }
                    paintChoices();
                    listener.onChanged();
                })
                .show();
    }

    private void chooseCustomer(String status) {
        if (readOnly || form == null) {
            return;
        }
        form.customerStatus = status;
        paintChoices();
        listener.onChanged();
    }

    private void selectPad(Pad target) {
        if (readOnly || form == null) {
            return;
        }
        padTarget = target;
        pad.setVisibility(View.VISIBLE);
        hideKeyboard();
        paintNumbers();
    }

    private void buildDiscounts() {
        discounts.removeAllViews();
        if (form == null) {
            return;
        }
        Context context = root.getContext();
        int margin = Math.round(4f * context.getResources().getDisplayMetrics().density);
        for (int pct : form.discountOptions) {
            TextView chip = new TextView(context);
            chip.setText(context.getString(R.string.discount_chip, pct));
            chip.setGravity(android.view.Gravity.CENTER);
            chip.setMinWidth(Math.round(72f * context.getResources().getDisplayMetrics().density));
            chip.setMinHeight(context.getResources().getDimensionPixelSize(R.dimen.min_touch));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            params.setMarginEnd(margin);
            chip.setLayoutParams(params);
            int chosen = pct;
            chip.setOnClickListener(v -> {
                if (readOnly) {
                    return;
                }
                form.discountPct = chosen;
                paintNumbers();
                listener.onChanged();
            });
            chip.setTag(pct);
            discounts.addView(chip);
        }
    }

    private void paintChoices() {
        if (form == null) {
            return;
        }
        brand.setText(brandLabel());
        category.setText(categoryLabel());
        categoryOther.setVisibility(form.otherCategory ? View.VISIBLE : View.GONE);
        paintToggle(oldCustomer, "OLD".equals(form.customerStatus));
        paintToggle(newCustomer, "NEW".equals(form.customerStatus));
        if (form.systemPriceCents == null) {
            systemPrice.setText(R.string.store_empty);
        } else {
            systemPrice.setText(Money.toDisplay(form.systemPriceCents));
        }
    }

    private void paintNumbers() {
        if (form == null) {
            return;
        }
        Long cents = form.price.cents();
        price.setText(cents == null ? root.getContext().getString(R.string.store_empty) : Money.toDisplay(cents));
        qty.setText(String.valueOf(form.quantity()));
        price.setBackgroundResource(padTarget == Pad.PRICE ? R.drawable.bg_field_on : R.drawable.bg_card);
        qty.setBackgroundResource(padTarget == Pad.QTY ? R.drawable.bg_field_on : R.drawable.bg_card);
        int shownQty = form.quantity();
        if (cents == null || cents <= 0 || shownQty < 1) {
            total.setText(R.string.store_empty);
        } else {
            total.setText(Money.toDisplay(LineCalculator.line(cents, shownQty, form.discountPct).netCents));
        }
        summary.setText(root.getContext().getString(R.string.line_summary, shownQty));
        for (int i = 0; i < discounts.getChildCount(); i++) {
            View child = discounts.getChildAt(i);
            if (child instanceof TextView && child.getTag() instanceof Integer) {
                paintToggle((TextView) child, ((Integer) child.getTag()) == form.discountPct);
            }
        }
    }

    private void paintToggle(TextView view, boolean selected) {
        view.setBackgroundResource(selected ? R.drawable.bg_field_on : R.drawable.bg_card);
        view.setTextColor(view.getContext().getColor(selected ? R.color.primary_blue : R.color.text_primary));
    }

    private String brandLabel() {
        if (form.brandCode == null || form.brandCode.isEmpty()) {
            return root.getContext().getString(R.string.choose_brand);
        }
        if (context != null) {
            for (BrandEntity brandRow : context.brands) {
                if (form.brandCode.equals(brandRow.brandCode)) {
                    return brandRow.name == null || brandRow.name.isEmpty() ? brandRow.brandCode : brandRow.name;
                }
            }
        }
        return form.brandCode;
    }

    private String categoryLabel() {
        if (form.otherCategory) {
            return root.getContext().getString(R.string.category_other);
        }
        if (form.categoryName != null && !form.categoryName.isEmpty()) {
            return form.categoryName;
        }
        return root.getContext().getString(R.string.choose_category);
    }

    private void clearErrors() {
        showErrors(null, null);
        noMatchView(false);
        unknown.setVisibility(View.GONE);
    }

    private void noMatchView(boolean show) {
        noMatch.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void flag(int id, boolean show) {
        root.findViewById(id).setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private String gateMessage(List<String> errors, Gate gate) {
        if (errors == null || gate == null) {
            return "";
        }
        Context context = root.getContext();
        if (errors.contains(LineForm.ERR_LINES)) {
            return context.getString(R.string.too_many_lines, Limits.lines(gate.maxLines));
        }
        if (errors.contains(LineForm.ERR_OPEN)) {
            return context.getString(R.string.too_many_open, Limits.openEntries(gate.maxOpen));
        }
        if (errors.contains(LineForm.ERR_DATE)) {
            return context.getString(R.string.date_view_only);
        }
        if (errors.contains(LineForm.ERR_LOCKED)) {
            return context.getString(R.string.promo_locked_edit);
        }
        if (errors.contains(LineForm.ERR_REOPEN)) {
            return context.getString(R.string.reopen_to_edit);
        }
        return "";
    }

    private void showKeyboard(View view) {
        InputMethodManager imm = (InputMethodManager) view.getContext()
                .getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) root.getContext()
                .getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(root.getWindowToken(), 0);
        }
    }
}
