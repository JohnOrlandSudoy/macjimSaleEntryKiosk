package com.macjim.saleskiosk.ui.dsr;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.macjim.saleskiosk.KioskActivity;
import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.data.LockedException;
import com.macjim.saleskiosk.data.db.entity.AuditLogEntity;
import com.macjim.saleskiosk.data.db.entity.SaleLineEntity;
import com.macjim.saleskiosk.ui.common.BaseSheet;
import com.macjim.saleskiosk.ui.dsr.LineForm.Gate;

import java.util.Arrays;
import java.util.List;

/** Edit or view one line. PENDING and SENT stay view-only. CLOSED needs Reopen first. */
public class LineEditSheet extends BaseSheet {

    private static final String ARG_LINE = "line";

    public static LineEditSheet create(String lineId) {
        LineEditSheet sheet = new LineEditSheet();
        Bundle args = new Bundle();
        args.putString(ARG_LINE, lineId);
        sheet.setArguments(args);
        return sheet;
    }

    private LineSheetController ui;
    private final LineSearch search = new LineSearch();
    private String lineId = "";
    private boolean saving;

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
        lineId = args == null ? "" : args.getString(ARG_LINE, "");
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
                clearUnsaved();
                dismiss();
            }

            @Override
            public void onDelete() {
                confirmDelete();
            }
        });
        load();
    }

    @Override
    public void onStart() {
        super.onStart();
        LineSheetController.prepareWindow(getDialog());
    }

    @Override
    public void onDestroyView() {
        ui = null;
        super.onDestroyView();
    }

    private void load() {
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            LineContext ctx;
            try {
                ctx = LineContext.forLine(locator.database(), lineId,
                        BusinessDates.todayManila(locator.clock()));
            } catch (RuntimeException e) {
                ctx = null;
            }
            LineContext ready = ctx;
            locator.executors().main().execute(() -> {
                if (!isAdded() || ui == null) {
                    return;
                }
                if (ready == null || ready.line == null) {
                    dismiss();
                    tell(getString(R.string.storage_error));
                    return;
                }
                LineForm form = LineForm.from(ready.line);
                form.discountOptions = withDiscount(ready.discounts, form.discountPct);
                boolean readOnly = ready.readOnly();
                ui.bind(form, ready, readOnly, true);
                String name = form.itemName == null || form.itemName.isEmpty() ? form.stockNo : form.itemName;
                ui.setTitle(getString(R.string.edit_item_title, name));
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
            boolean saved = false;
            boolean storage = false;
            try {
                LineContext ctx = LineContext.forLine(locator.database(), lineId,
                        BusinessDates.todayManila(locator.clock()));
                gate = ctx.gate(false);
                errors = snapshot.errors(gate);
                if (errors.isEmpty() && ctx.line != null) {
                    long now = locator.clock().nowManila().toInstant().toEpochMilli();
                    SaleLineEntity line = snapshot.toEntity(ctx.date, ctx.promoCode, now);
                    locator.database().saleLineDao().update(line);
                    saved = true;
                }
            } catch (LockedException e) {
                errors = java.util.Collections.singletonList(LineForm.ERR_LOCKED);
            } catch (RuntimeException e) {
                storage = true;
            }
            List<String> shown = errors;
            Gate shownGate = gate;
            boolean ok = saved;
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
                if (!ok) {
                    ui.showErrors(shown, shownGate);
                    return;
                }
                finish(getString(R.string.item_updated));
            });
        });
    }

    private void confirmDelete() {
        if (saving) {
            return;
        }
        new AlertDialog.Builder(requireContext())
                .setMessage(R.string.delete_line_confirm)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete_line, (dialog, which) -> delete())
                .show();
    }

    private void delete() {
        if (saving) {
            return;
        }
        saving = true;
        if (ui != null) {
            ui.setSaving(true);
        }
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            boolean ok = false;
            boolean locked = false;
            try {
                long now = locator.clock().nowManila().toInstant().toEpochMilli();
                locator.database().saleLineDao().delete(lineId);
                AuditLogEntity audit = new AuditLogEntity();
                audit.at = now;
                audit.type = "DELETE_LINE";
                audit.detail = lineId;
                locator.database().auditDao().insert(audit);
                ok = true;
            } catch (LockedException e) {
                locked = true;
            } catch (RuntimeException e) {
                ok = false;
            }
            boolean deleted = ok;
            boolean blocked = locked;
            locator.executors().main().execute(() -> {
                saving = false;
                if (!isAdded() || ui == null) {
                    return;
                }
                ui.setSaving(false);
                if (deleted) {
                    String message = getString(R.string.line_deleted);
                    finish(message);
                    return;
                }
                if (blocked) {
                    ui.showErrors(java.util.Collections.singletonList(LineForm.ERR_LOCKED),
                            new Gate(false, "SENT", true, 0, 64, 0, 40, null, null, 7));
                    return;
                }
                tell(getString(R.string.storage_error));
            });
        });
    }

    private void finish(String snack) {
        clearUnsaved();
        Fragment parent = getParentFragment();
        dismiss();
        if (parent instanceof DsrFragment) {
            ((DsrFragment) parent).onLinesChanged(snack);
        }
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

    private static int[] withDiscount(int[] options, int current) {
        for (int option : options) {
            if (option == current) {
                return options;
            }
        }
        int[] copy = Arrays.copyOf(options, options.length + 1);
        copy[options.length] = current;
        return copy;
    }
}
