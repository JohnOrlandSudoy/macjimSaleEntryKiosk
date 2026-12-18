package com.macjim.saleskiosk.ui.dsr;

import android.app.Dialog;
import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.core.Limits;
import com.macjim.saleskiosk.core.LineCalculator;
import com.macjim.saleskiosk.core.Money;
import com.macjim.saleskiosk.ui.common.NumPadView;
import com.macjim.saleskiosk.ui.dsr.LineForm.Gate;

import java.util.List;

/** Shared fields for Add item and Edit item. V2: barcode, price, discount, qty fixed at 1. */
final class LineSheetController {

    private enum ActiveField {
        NONE,
        BARCODE,
        PRICE
    }

    interface Listener {
        void onChanged();

        void onDone();

        void onCancel();

        void onDelete();
    }

    private final View root;
    private final Listener listener;
    private Dialog dialog;
    private LineForm form;
    private LineContext context;
    private boolean readOnly;
    private boolean rendering;
    private boolean padVisible;
    /** Soft-keyboard typing for barcode; false = scanner mode (default). */
    private boolean barcodeManualType;
    private ActiveField active = ActiveField.NONE;

    private final TextView title;
    private final TextView viewOnly;
    private final EditText barcode;
    private final ImageButton barcodeType;
    private final TextView price;
    private final TextView qty;
    private final LinearLayout discounts;
    private final TextView total;
    private final TextView gateError;
    private final View padWrap;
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
        barcodeType = root.findViewById(R.id.line_barcode_type);
        price = root.findViewById(R.id.line_price);
        qty = root.findViewById(R.id.line_qty);
        discounts = root.findViewById(R.id.line_discounts);
        total = root.findViewById(R.id.line_total);
        gateError = root.findViewById(R.id.line_gate);
        padWrap = root.findViewById(R.id.line_pad_wrap);
        pad = root.findViewById(R.id.line_pad);
        summary = root.findViewById(R.id.line_summary);
        delete = root.findViewById(R.id.line_delete);
        done = root.findViewById(R.id.line_done);
        qty.setClickable(false);
        qty.setFocusable(false);
        price.setFocusable(true);
        price.setFocusableInTouchMode(true);
        barcode.setShowSoftInputOnFocus(false);
        barcode.setOnFocusChangeListener((v, hasFocus) -> {
            if (readOnly) {
                return;
            }
            if (hasFocus && !padVisible) {
                active = ActiveField.BARCODE;
                paintFocus();
            } else if (!hasFocus && active == ActiveField.BARCODE && !padVisible && !barcodeManualType) {
                active = ActiveField.NONE;
                paintFocus();
            }
        });
        watch(barcode, () -> {
            String text = barcode.getText().toString();
            if (text.length() > LineForm.BARCODE_MAX_LEN) {
                text = text.substring(0, LineForm.BARCODE_MAX_LEN);
                rendering = true;
                barcode.setText(text);
                barcode.setSelection(text.length());
                rendering = false;
            }
            form.barcode = text;
            if (LineForm.shouldFocusPrice(text)) {
                showPad();
            }
        });
        View.OnClickListener typeBarcode = v -> {
            if (readOnly) {
                return;
            }
            selectBarcodeForTyping();
        };
        barcode.setOnClickListener(typeBarcode);
        barcodeType.setOnClickListener(typeBarcode);
        price.setOnClickListener(v -> {
            if (readOnly) {
                return;
            }
            showPad();
        });
        root.findViewById(R.id.line_pad_hide).setOnClickListener(v -> hidePad());
        root.findViewById(R.id.line_cancel).setOnClickListener(v -> listener.onCancel());
        delete.setOnClickListener(v -> listener.onDelete());
        done.setOnClickListener(v -> listener.onDone());
        pad.setListener(new NumPadView.Listener() {
            @Override
            public void onDigit(char digit) {
                if (form == null || readOnly) {
                    return;
                }
                form.price.digit(digit);
                paintNumbers();
                listener.onChanged();
            }

            @Override
            public void onClear() {
                if (form == null || readOnly) {
                    return;
                }
                form.price.clear();
                paintNumbers();
                listener.onChanged();
            }

            @Override
            public void onBackspace() {
                if (form == null || readOnly) {
                    return;
                }
                form.price.backspace();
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

    void attachDialog(Dialog dialog) {
        this.dialog = dialog;
        prepareWindow(dialog);
    }

    void bind(LineForm form, LineContext context, boolean readOnly, boolean showDelete) {
        this.form = form;
        this.context = context;
        this.readOnly = readOnly;
        rendering = true;
        barcode.setText(form.barcode);
        rendering = false;
        form.qty.setValue(1);
        barcode.setEnabled(!readOnly);
        price.setClickable(!readOnly);
        price.setEnabled(!readOnly);
        barcodeType.setVisibility(readOnly ? View.GONE : View.VISIBLE);
        barcodeType.setEnabled(!readOnly);
        done.setVisibility(readOnly ? View.GONE : View.VISIBLE);
        delete.setVisibility(!readOnly && showDelete ? View.VISIBLE : View.GONE);
        viewOnly.setVisibility(readOnly ? View.VISIBLE : View.GONE);
        padVisible = false;
        barcodeManualType = false;
        padWrap.setVisibility(View.GONE);
        active = ActiveField.NONE;
        buildDiscounts();
        paintNumbers();
        clearErrors();
        if (readOnly) {
            paintFocus();
        } else {
            enterScannerMode();
        }
    }

    LineForm form() {
        return form;
    }

    String barcodeText() {
        return barcode.getText().toString();
    }

    void setTitle(String text) {
        title.setText(text);
    }

    void showScanned(String code) {
        if (form == null) {
            return;
        }
        form.entryMethod = "SCAN";
        form.barcode = code == null ? "" : code;
        if (form.barcode.length() > LineForm.BARCODE_MAX_LEN) {
            form.barcode = form.barcode.substring(0, LineForm.BARCODE_MAX_LEN);
        }
        form.qty.setValue(1);
        rendering = true;
        barcode.setText(form.barcode);
        rendering = false;
        barcode.setEnabled(!readOnly);
        paintNumbers();
        if (LineForm.shouldFocusPrice(form.barcode)) {
            showPad();
        } else {
            enterScannerMode();
        }
    }

    void rebind() {
        if (form == null || context == null) {
            return;
        }
        bind(form, context, readOnly, false);
    }

    /**
     * Keep barcode focused for the scanner without opening the soft keyboard.
     * No-op while the user is in manual-type mode so Samsung BT keyboard settings
     * and the soft keyboard are not fought by a focus reset.
     */
    void focusBarcode() {
        if (barcodeManualType) {
            return;
        }
        enterScannerMode();
    }

    void focusPrice() {
        if (readOnly) {
            return;
        }
        showPad();
    }

    void showErrors(List<String> errors, Gate gate) {
        boolean any = errors != null && !errors.isEmpty();
        flag(R.id.err_barcode, any && errors.contains(LineForm.ERR_BARCODE));
        flag(R.id.err_price, any && errors.contains(LineForm.ERR_PRICE));
        String block = gateMessage(errors, gate);
        gateError.setText(block);
        gateError.setVisibility(block.isEmpty() ? View.GONE : View.VISIBLE);
        if (!readOnly && any && errors.contains(LineForm.ERR_PRICE)) {
            showPad();
        }
    }

    void setSaving(boolean saving) {
        done.setEnabled(!saving);
        delete.setEnabled(!saving);
    }

    private void watch(EditText field, Runnable assign) {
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
                assign.run();
                listener.onChanged();
            }
        });
    }

    private void selectBarcodeForTyping() {
        if (readOnly || form == null) {
            return;
        }
        padVisible = false;
        padWrap.setVisibility(View.GONE);
        barcodeManualType = true;
        active = ActiveField.BARCODE;
        barcode.setShowSoftInputOnFocus(true);
        setSoftInputVisible(true);
        barcode.requestFocus();
        if (barcode.getText() != null) {
            barcode.setSelection(barcode.getText().length());
        }
        paintFocus();
        barcode.post(() -> showKeyboard(barcode));
    }

    private void enterScannerMode() {
        if (readOnly) {
            barcodeManualType = false;
            active = ActiveField.NONE;
            paintFocus();
            return;
        }
        padVisible = false;
        padWrap.setVisibility(View.GONE);
        barcodeManualType = false;
        active = ActiveField.BARCODE;
        barcode.setShowSoftInputOnFocus(false);
        setSoftInputVisible(false);
        barcode.requestFocus();
        hideKeyboard();
        paintFocus();
    }

    private void showPad() {
        if (readOnly || form == null) {
            return;
        }
        barcodeManualType = false;
        padVisible = true;
        padWrap.setVisibility(View.VISIBLE);
        active = ActiveField.PRICE;
        barcode.setShowSoftInputOnFocus(false);
        setSoftInputVisible(false);
        hideKeyboard();
        price.requestFocus();
        paintNumbers();
    }

    private void hidePad() {
        if (readOnly) {
            return;
        }
        // Keep typed price; return to scanner mode for the next scan.
        enterScannerMode();
    }

    private void setSoftInputVisible(boolean visible) {
        if (dialog == null || dialog.getWindow() == null) {
            return;
        }
        int mode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | (visible
                ? WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                : WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        dialog.getWindow().setSoftInputMode(mode);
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

    private void paintNumbers() {
        if (form == null) {
            return;
        }
        Long cents = form.price.cents();
        price.setText(cents == null ? root.getContext().getString(R.string.store_empty) : Money.toDisplay(cents));
        qty.setText("1");
        qty.setBackgroundResource(R.drawable.bg_field_muted);
        qty.setTextColor(root.getContext().getColor(R.color.text_secondary));
        int shownQty = form.quantity();
        if (cents == null || cents <= 0) {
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
        paintFocus();
    }

    private void paintFocus() {
        if (readOnly) {
            barcode.setBackgroundResource(R.drawable.bg_card);
            price.setBackgroundResource(R.drawable.bg_card);
            return;
        }
        // Price highlight only while the in-app numpad is open.
        boolean priceOn = active == ActiveField.PRICE && padVisible;
        // Barcode highlight while it is the active field and the numpad is hidden.
        boolean barcodeOn = active == ActiveField.BARCODE && !padVisible;
        barcode.setBackgroundResource(barcodeOn ? R.drawable.bg_field_on : R.drawable.bg_card);
        price.setBackgroundResource(priceOn ? R.drawable.bg_field_on : R.drawable.bg_card);
    }

    private void paintToggle(TextView view, boolean selected) {
        view.setBackgroundResource(selected ? R.drawable.bg_field_on : R.drawable.bg_card);
        view.setTextColor(view.getContext().getColor(selected ? R.color.primary_blue : R.color.text_primary));
    }

    private void clearErrors() {
        showErrors(null, null);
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
            // Explicit show after opting into manual type (helps when a BT scanner is paired).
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
