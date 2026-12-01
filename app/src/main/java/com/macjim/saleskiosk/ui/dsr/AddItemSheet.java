package com.macjim.saleskiosk.ui.dsr;

import android.app.Dialog;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.macjim.saleskiosk.KioskActivity;
import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.data.LockedException;
import com.macjim.saleskiosk.data.db.entity.BrandEntity;
import com.macjim.saleskiosk.data.db.entity.SaleLineEntity;
import com.macjim.saleskiosk.scanner.ScanListener;
import com.macjim.saleskiosk.ui.common.BaseSheet;
import com.macjim.saleskiosk.ui.dsr.LineForm.Gate;

import java.util.List;
import java.util.UUID;

/** Add one line. A scan fills the barcode only and locks qty at 1. */
public class AddItemSheet extends BaseSheet implements ScanListener {

    private static final String ARG_DATE = "date";
    private static final String ARG_PROMO = "promo";
    private static final String ARG_CODE = "code";

    public static AddItemSheet create(String date, String promoCode) {
        return create(date, promoCode, "");
    }

    public static AddItemSheet create(String date, String promoCode, String barcode) {
        AddItemSheet sheet = new AddItemSheet();
        Bundle args = new Bundle();
        args.putString(ARG_DATE, date);
        args.putString(ARG_PROMO, promoCode);
        args.putString(ARG_CODE, barcode == null ? "" : barcode);
        sheet.setArguments(args);
        return sheet;
    }

    private LineSheetController ui;
    private final LineSearch search = new LineSearch();
    private String date = "";
    private String promo = "";
    private boolean saving;
    private String pendingCode;
    private String queuedScan;
    private ViewTreeObserver.OnWindowFocusChangeListener focusListener;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_line, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Bundle args = getArguments();
        date = args == null ? "" : args.getString(ARG_DATE, "");
        promo = args == null ? "" : args.getString(ARG_PROMO, "");
        ui = new LineSheetController(view, new LineSheetController.Listener() {
            @Override
            public void onChanged() {
                markUnsaved();
            }

            @Override
            public void onSearch() {
                search.query(ui, online());
            }

            @Override
            public void onDone() {
                save();
            }

            @Override
            public void onCancel() {
                queuedScan = null;
                clearUnsaved();
                dismiss();
            }

            @Override
            public void onDelete() {
            }
        });
        load();
    }

    @Override
    public void onStart() {
        super.onStart();
        LineSheetController.prepareWindow(getDialog());
        Dialog dialog = getDialog();
        if (dialog != null && dialog.getWindow() != null) {
            focusListener = hasFocus -> {
                if (hasFocus && ui != null) {
                    ui.focusBarcode();
                }
            };
            dialog.getWindow().getDecorView().getViewTreeObserver()
                    .addOnWindowFocusChangeListener(focusListener);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (ui != null) {
            ui.focusBarcode();
        }
    }

    @Override
    public void onDestroyView() {
        Dialog dialog = getDialog();
        if (dialog != null && dialog.getWindow() != null && focusListener != null) {
            dialog.getWindow().getDecorView().getViewTreeObserver()
                    .removeOnWindowFocusChangeListener(focusListener);
        }
        focusListener = null;
        ui = null;
        super.onDestroyView();
    }

    private void load() {
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            LineContext ctx;
            try {
                ctx = LineContext.forPromo(locator.database(), date, promo,
                        BusinessDates.todayManila(locator.clock()));
            } catch (RuntimeException e) {
                ctx = null;
            }
            LineContext ready = ctx;
            locator.executors().main().execute(() -> {
                if (!isAdded() || ui == null) {
                    return;
                }
                if (ready == null) {
                    dismiss();
                    return;
                }
                LineForm form = new LineForm();
                form.discountOptions = ready.discounts;
                form.discountPct = defaultDiscount(ready.discounts);
                Bundle args = getArguments();
                String scanned = args == null ? "" : args.getString(ARG_CODE, "");
                boolean fromScan = scanned != null && !scanned.isEmpty();
                if (!fromScan && brandExists(ready, ready.defaultBrand)) {
                    form.brandCode = ready.defaultBrand;
                }
                if (fromScan) {
                    form.entryMethod = "SCAN";
                    form.barcode = scanned;
                }
                boolean locked = ready.readOnly();
                ui.bind(form, ready, locked, false);
                ui.setTitle(getString(R.string.add_item_title, ready.displayName));
                ui.focusBarcode();
                String waiting = pendingCode;
                pendingCode = null;
                if (waiting != null && !waiting.isEmpty()
                        && !waiting.equals(ui.barcodeText().trim())) {
                    onScan(waiting);
                } else if (!ui.barcodeText().trim().isEmpty()) {
                    search.query(ui, online());
                }
            });
        });
    }

    private void save() {
        if (saving || ui == null || ui.form() == null) {
            return;
        }
        saving = true;
        ui.setSaving(true);
        LineForm snapshot = ui.form().copy();
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            List<String> errors = java.util.Collections.emptyList();
            Gate gate = null;
            String snack = null;
            boolean storage = false;
            try {
                LineContext ctx = LineContext.forPromo(locator.database(), date, promo,
                        BusinessDates.todayManila(locator.clock()));
                gate = ctx.gate(true);
                errors = snapshot.errors(gate);
                if (errors.isEmpty()) {
                    long now = locator.clock().nowManila().toInstant().toEpochMilli();
                    snapshot.lineId = UUID.randomUUID().toString();
                    SaleLineEntity line = snapshot.toEntity(date, promo, now);
                    locator.database().saleLineDao().insertNew(line);
                    snack = ctx.displayName;
                }
            } catch (LockedException e) {
                errors = java.util.Collections.singletonList(LineForm.ERR_LOCKED);
            } catch (RuntimeException e) {
                storage = true;
            }
            List<String> shown = errors;
            Gate shownGate = gate;
            String name = snack;
            boolean failed = storage;
            locator.executors().main().execute(() -> {
                saving = false;
                if (!isAdded() || ui == null) {
                    return;
                }
                ui.setSaving(false);
                if (failed) {
                    tell(getString(R.string.storage_error));
                    return;
                }
                if (name == null) {
                    ui.showErrors(shown, shownGate);
                    return;
                }
                String message = getString(R.string.added_to, name);
                String next = queuedScan;
                queuedScan = null;
                clearUnsaved();
                Fragment parent = getParentFragment();
                dismiss();
                if (parent instanceof DsrFragment) {
                    ((DsrFragment) parent).onLinesChanged(message);
                    if (next != null && !next.isEmpty()) {
                        ((DsrFragment) parent).openScanned(promo, next);
                    }
                }
            });
        });
    }

    @Override
    public void onScan(String code) {
        if (code == null || code.isEmpty() || !isAdded()) {
            return;
        }
        if (ui == null || ui.form() == null) {
            pendingCode = code;
            return;
        }
        if (ui.barcodeText().trim().isEmpty()) {
            applyScan(code);
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setMessage(R.string.save_current_item)
                .setPositiveButton(R.string.save, (dialog, which) -> {
                    queuedScan = code;
                    save();
                })
                .setNegativeButton(R.string.discard, (dialog, which) -> discardFor(code))
                .show();
    }

    private void applyScan(String code) {
        ui.showScanned(code);
        markUnsaved();
        search.query(ui, online());
    }

    private void discardFor(String code) {
        LineForm form = ui.form();
        if (form == null) {
            return;
        }
        form.itemId = null;
        form.itemName = "";
        form.stockNo = "";
        form.categoryCode = "";
        form.categoryName = "";
        form.categoryText = "";
        form.otherCategory = false;
        form.systemPriceCents = null;
        form.price.clear();
        form.customerStatus = "";
        form.customerProfile = "";
        form.entryMethod = "SCAN";
        form.barcode = code;
        form.qty.setValue(1);
        ui.rebind();
        ui.focusBarcode();
        markUnsaved();
        search.query(ui, online());
    }

    private void tell(String message) {
        Fragment parent = getParentFragment();
        if (parent instanceof DsrFragment) {
            ((DsrFragment) parent).onLinesChanged(message);
        }
    }

    private void markUnsaved() {
        if (getActivity() instanceof KioskActivity) {
            ((KioskActivity) getActivity()).markUnsavedEntry();
        }
    }

    private void clearUnsaved() {
        if (getActivity() instanceof KioskActivity) {
            ((KioskActivity) getActivity()).clearUnsavedEntry();
        }
    }

    private boolean online() {
        ConnectivityManager connectivity = (ConnectivityManager)
                requireContext().getSystemService(Context.CONNECTIVITY_SERVICE);
        Network network = connectivity == null ? null : connectivity.getActiveNetwork();
        return network != null;
    }

    private static boolean brandExists(LineContext ctx, String code) {
        if (code == null || code.isEmpty()) {
            return false;
        }
        for (BrandEntity brand : ctx.brands) {
            if (code.equals(brand.brandCode)) {
                return true;
            }
        }
        return false;
    }

    private static int defaultDiscount(int[] options) {
        for (int option : options) {
            if (option == 0) {
                return 0;
            }
        }
        return options.length == 0 ? 0 : options[0];
    }
}
