package com.macjim.saleskiosk.ui.recon;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.core.Money;
import com.macjim.saleskiosk.core.StatusMachine;
import com.macjim.saleskiosk.data.LockedException;
import com.macjim.saleskiosk.data.db.entity.AuditLogEntity;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;
import com.macjim.saleskiosk.ui.common.BaseSheet;
import com.macjim.saleskiosk.ui.common.NumPadView;
import com.macjim.saleskiosk.ui.dsr.LineForm;

/** Cash recon for one CLOSED promo. Save keeps status CLOSED. */
public class ReconPromoSheet extends BaseSheet {

    private static final String ARG_DATE = "date";
    private static final String ARG_PROMO = "promo";
    private static final String ARG_NAME = "name";
    private static final String ARG_TOTAL = "total";

    public static ReconPromoSheet create(String date, String promoCode, String name, long totalCents) {
        ReconPromoSheet sheet = new ReconPromoSheet();
        Bundle args = new Bundle();
        args.putString(ARG_DATE, date);
        args.putString(ARG_PROMO, promoCode);
        args.putString(ARG_NAME, name);
        args.putLong(ARG_TOTAL, totalCents);
        sheet.setArguments(args);
        return sheet;
    }

    private final LineForm.PriceDigits cash = new LineForm.PriceDigits();
    private String date = "";
    private String promo = "";
    private long total;
    private TextView cashView;
    private TextView diff;
    private TextView error;
    private boolean saving;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_recon, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Bundle args = getArguments();
        date = args == null ? "" : args.getString(ARG_DATE, "");
        promo = args == null ? "" : args.getString(ARG_PROMO, "");
        String name = args == null ? "" : args.getString(ARG_NAME, "");
        total = args == null ? 0L : args.getLong(ARG_TOTAL);
        TextView title = view.findViewById(R.id.recon_sheet_title);
        title.setText(getString(R.string.recon_sheet_title, name));
        TextView totalView = view.findViewById(R.id.recon_sheet_total);
        totalView.setText(getString(R.string.recon_total, Money.toDisplay(total)));
        cashView = view.findViewById(R.id.recon_sheet_cash);
        diff = view.findViewById(R.id.recon_sheet_diff);
        error = view.findViewById(R.id.recon_sheet_error);
        view.findViewById(R.id.recon_sheet_cancel).setOnClickListener(v -> dismiss());
        view.findViewById(R.id.recon_sheet_save).setOnClickListener(v -> save());
        NumPadView pad = view.findViewById(R.id.recon_pad);
        pad.setListener(new NumPadView.Listener() {
            @Override
            public void onDigit(char digit) {
                cash.digit(digit);
                paint();
            }

            @Override
            public void onClear() {
                cash.clear();
                paint();
            }

            @Override
            public void onBackspace() {
                cash.backspace();
                paint();
            }
        });
        load();
    }

    private void load() {
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            PromoDayEntity entity = null;
            try {
                entity = locator.database().promoDayDao().get(date, promo);
            } catch (RuntimeException ignored) {
                entity = null;
            }
            PromoDayEntity ready = entity;
            locator.executors().main().execute(() -> {
                if (!isAdded() || ready == null) {
                    return;
                }
                if (ready.reconCashCents != null) {
                    cash.setCents(ready.reconCashCents);
                }
                paint();
            });
        });
    }

    private void paint() {
        if (!isAdded()) {
            return;
        }
        cashView.setText(getString(R.string.recon_cash, money(cash)));
        Long cashCents = cash.cents();
        boolean balanced = ReconRules.balanced(total, cashCents, null);
        if (balanced) {
            diff.setText(R.string.recon_balanced);
            diff.setTextColor(ContextCompat.getColor(requireContext(), R.color.green));
        } else {
            diff.setText(getString(R.string.recon_diff, Money.toDisplay(
                    ReconRules.difference(total, cashCents, null))));
            diff.setTextColor(ContextCompat.getColor(requireContext(), R.color.red));
        }
    }

    private String money(LineForm.PriceDigits digits) {
        Long cents = digits.cents();
        return Money.toDisplay(cents == null ? 0L : cents);
    }

    private void save() {
        if (saving) {
            return;
        }
        saving = true;
        long cashCents = cash.cents() == null ? 0L : cash.cents();
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            String errorCode;
            try {
                errorCode = locator.database().runInTransaction(() -> write(locator, cashCents));
            } catch (LockedException e) {
                errorCode = StatusMachine.ERR_LOCKED;
            } catch (RuntimeException e) {
                errorCode = "storage";
            }
            String shown = errorCode;
            locator.executors().main().execute(() -> finished(shown));
        });
    }

    private String write(ServiceLocator locator, long cashCents) {
        PromoDayEntity entity = locator.database().promoDayDao().get(date, promo);
        if (entity == null) {
            return StatusMachine.ERR_STATUS;
        }
        StatusMachine.Day day = new StatusMachine.Day();
        day.status = entity.status;
        day.locked = entity.locked;
        day.closed = entity.closed;
        day.dayOff = entity.dayOff;
        day.manualTotalCents = entity.manualTotalCents;
        long now = locator.clock().nowManila().toInstant().toEpochMilli();
        String error = StatusMachine.saveRecon(day, cashCents, 0L, total, now);
        if (error != null) {
            return error;
        }
        entity.status = day.status;
        entity.closed = day.closed;
        entity.reconCashCents = day.reconCashCents;
        entity.reconCardCents = day.reconCardCents;
        entity.reconSavedAt = day.reconSavedAt;
        entity.updatedAt = now;
        locator.database().promoDayDao().upsert(entity);
        AuditLogEntity audit = new AuditLogEntity();
        audit.at = now;
        audit.type = "RECON";
        audit.detail = date + " " + promo;
        locator.database().auditDao().insert(audit);
        return null;
    }

    private void finished(String errorCode) {
        saving = false;
        if (!isAdded()) {
            return;
        }
        if (errorCode == null) {
            Fragment parent = getParentFragment();
            dismiss();
            if (parent instanceof ReconFragment && parent.getView() != null) {
                parent.onResume();
            }
            return;
        }
        error.setVisibility(View.VISIBLE);
        error.setText("storage".equals(errorCode)
                ? getString(R.string.storage_error)
                : getString(R.string.promo_status_blocked));
    }
}