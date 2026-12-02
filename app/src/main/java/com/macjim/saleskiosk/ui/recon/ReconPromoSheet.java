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

/** Cash and card for one closed promo. Save moves it to AWAIT RECON. */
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
    private final LineForm.PriceDigits card = new LineForm.PriceDigits();
    private boolean cashTarget = true;
    private String date = "";
    private String promo = "";
    private String name = "";
    private long total;
    private TextView cashView;
    private TextView cardView;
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
        name = args == null ? "" : args.getString(ARG_NAME, "");
        total = args == null ? 0L : args.getLong(ARG_TOTAL);
        TextView title = view.findViewById(R.id.recon_sheet_title);
        title.setText(getString(R.string.recon_sheet_title, name));
        TextView totalView = view.findViewById(R.id.recon_sheet_total);
        totalView.setText(getString(R.string.recon_total, Money.toDisplay(total)));
        cashView = view.findViewById(R.id.recon_sheet_cash);
        cardView = view.findViewById(R.id.recon_sheet_card);
        diff = view.findViewById(R.id.recon_sheet_diff);
        error = view.findViewById(R.id.recon_sheet_error);
        cashView.setOnClickListener(v -> {
            cashTarget = true;
            paint();
        });
        cardView.setOnClickListener(v -> {
            cashTarget = false;
            paint();
        });
        view.findViewById(R.id.recon_sheet_fill).setOnClickListener(v -> {
            cash.setCents(total);
            card.clear();
            cashTarget = true;
            paint();
        });
        view.findViewById(R.id.recon_sheet_cancel).setOnClickListener(v -> dismiss());
        view.findViewById(R.id.recon_sheet_save).setOnClickListener(v -> save());
        NumPadView pad = view.findViewById(R.id.recon_pad);
        pad.setListener(new NumPadView.Listener() {
            @Override
            public void onDigit(char digit) {
                target().digit(digit);
                paint();
            }

            @Override
            public void onClear() {
                target().clear();
                paint();
            }

            @Override
            public void onBackspace() {
                target().backspace();
                paint();
            }
        });
        load();
    }

    private LineForm.PriceDigits target() {
        return cashTarget ? cash : card;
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
                if (ready.reconCardCents != null) {
                    card.setCents(ready.reconCardCents);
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
        cardView.setText(getString(R.string.recon_card, money(card)));
        int active = ContextCompat.getColor(requireContext(), R.color.primary_blue);
        int plain = ContextCompat.getColor(requireContext(), R.color.text_primary);
        cashView.setTextColor(cashTarget ? active : plain);
        cardView.setTextColor(cashTarget ? plain : active);
        Long cashCents = cash.cents();
        Long cardCents = card.cents();
        boolean balanced = ReconRules.balanced(total, cashCents == null ? 0L : cashCents,
                cardCents == null ? 0L : cardCents);
        if (balanced) {
            diff.setText(R.string.recon_balanced);
            diff.setTextColor(ContextCompat.getColor(requireContext(), R.color.green));
        } else {
            diff.setText(getString(R.string.recon_diff, Money.toDisplay(
                    ReconRules.difference(total, cashCents, cardCents))));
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
        long cardCents = card.cents() == null ? 0L : card.cents();
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            String errorCode;
            try {
                errorCode = locator.database().runInTransaction(() -> write(locator, cashCents, cardCents));
            } catch (LockedException e) {
                errorCode = StatusMachine.ERR_LOCKED;
            } catch (RuntimeException e) {
                errorCode = "storage";
            }
            String shown = errorCode;
            locator.executors().main().execute(() -> finished(shown));
        });
    }

    private String write(ServiceLocator locator, long cashCents, long cardCents) {
        PromoDayEntity entity = locator.database().promoDayDao().get(date, promo);
        if (entity == null) {
            return StatusMachine.ERR_STATUS;
        }
        StatusMachine.Day day = new StatusMachine.Day();
        day.status = entity.status;
        day.locked = entity.locked;
        day.closed = entity.closed;
        day.dayOff = entity.dayOff;
        long now = locator.clock().nowManila().toInstant().toEpochMilli();
        String error = StatusMachine.saveRecon(day, cashCents, cardCents, total, now);
        if (error != null) {
            return error;
        }
        entity.status = day.status;
        entity.closed = day.closed;
        entity.reconCashCents = day.reconCashCents;
        entity.reconCardCents = day.reconCardCents;
        entity.manualTotalCents = day.manualTotalCents;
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
