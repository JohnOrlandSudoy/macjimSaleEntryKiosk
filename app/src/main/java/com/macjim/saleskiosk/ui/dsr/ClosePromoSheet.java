package com.macjim.saleskiosk.ui.dsr;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.core.Money;
import com.macjim.saleskiosk.data.db.entity.SaleLineEntity;
import com.macjim.saleskiosk.ui.common.BaseSheet;
import com.macjim.saleskiosk.ui.common.NumPadView;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

/** Confirms closing one promo that already has lines. Manual total must match system net. */
public class ClosePromoSheet extends BaseSheet {

    private static final String ARG_DATE = "date";
    private static final String ARG_PROMO = "promo";
    private static final String ARG_NAME = "name";

    public static ClosePromoSheet create(String date, String promoCode, String name) {
        ClosePromoSheet sheet = new ClosePromoSheet();
        Bundle args = new Bundle();
        args.putString(ARG_DATE, date);
        args.putString(ARG_PROMO, promoCode);
        args.putString(ARG_NAME, name);
        sheet.setArguments(args);
        return sheet;
    }

    private String date = "";
    private String promo = "";
    private String name = "";
    private TextView summary;
    private LinearLayout lines;
    private TextView systemTotal;
    private TextView manualAmount;
    private TextView manualError;
    private TextView error;
    private View done;
    private final LineForm.PriceDigits manual = new LineForm.PriceDigits();
    private long systemNet;
    private boolean saving;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_close, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Bundle args = getArguments();
        date = args == null ? "" : args.getString(ARG_DATE, "");
        promo = args == null ? "" : args.getString(ARG_PROMO, "");
        name = args == null ? "" : args.getString(ARG_NAME, "");
        TextView title = view.findViewById(R.id.close_title);
        LocalDate parsed = date.isEmpty() ? null : LocalDate.parse(date);
        String label = parsed == null ? date : BusinessDates.headerLabel(parsed);
        title.setText(getString(R.string.close_title, name, label));
        summary = view.findViewById(R.id.close_summary);
        lines = view.findViewById(R.id.close_lines);
        systemTotal = view.findViewById(R.id.close_system_total);
        manualAmount = view.findViewById(R.id.close_manual_amount);
        manualError = view.findViewById(R.id.close_manual_error);
        error = view.findViewById(R.id.close_error);
        done = view.findViewById(R.id.close_done);
        view.findViewById(R.id.close_cancel).setOnClickListener(v -> dismiss());
        done.setOnClickListener(v -> save());
        NumPadView pad = view.findViewById(R.id.close_pad);
        pad.setListener(new NumPadView.Listener() {
            @Override
            public void onDigit(char digit) {
                manual.digit(digit);
                paintManual();
            }

            @Override
            public void onClear() {
                manual.clear();
                paintManual();
            }

            @Override
            public void onBackspace() {
                manual.backspace();
                paintManual();
            }
        });
        load();
    }

    private void load() {
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            List<SaleLineEntity> rows;
            try {
                rows = locator.database().saleLineDao()
                        .linesForPromos(date, Collections.singletonList(promo));
            } catch (RuntimeException e) {
                rows = Collections.emptyList();
            }
            List<SaleLineEntity> ready = rows;
            locator.executors().main().execute(() -> showLines(ready));
        });
    }

    private void showLines(List<SaleLineEntity> rows) {
        if (!isAdded() || lines == null) {
            return;
        }
        lines.removeAllViews();
        long net = 0L;
        long qty = 0L;
        for (SaleLineEntity line : rows) {
            net += line.lineTotalCents;
            qty += line.qty;
            TextView row = new TextView(requireContext());
            String barcode = line.barcode == null || line.barcode.isEmpty()
                    ? getString(R.string.store_empty) : line.barcode;
            String disc = line.discountPct > 0
                    ? getString(R.string.line_disc, line.discountPct) : "";
            row.setText(getString(R.string.close_line, barcode,
                    Money.toDisplay(line.unitPriceCents), disc, line.qty,
                    Money.toDisplay(line.lineTotalCents)));
            row.setTextColor(requireContext().getColor(R.color.text_primary));
            row.setPadding(0, 12, 0, 12);
            lines.addView(row);
        }
        systemNet = net;
        summary.setText(getString(R.string.close_summary, rows.size(), qty, Money.toDisplay(net)));
        systemTotal.setText(Money.toDisplay(net));
        paintManual();
    }

    private void paintManual() {
        if (manualAmount == null) {
            return;
        }
        Long cents = manual.cents();
        manualAmount.setText(cents == null ? getString(R.string.store_empty) : Money.toDisplay(cents));
        boolean match = cents != null && cents == systemNet;
        manualError.setVisibility(cents != null && !match ? View.VISIBLE : View.GONE);
    }

    private void save() {
        if (saving) {
            return;
        }
        Long cents = manual.cents();
        if (cents == null || cents != systemNet) {
            manualError.setVisibility(View.VISIBLE);
            return;
        }
        saving = true;
        done.setEnabled(false);
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            PromoActions.Result result = PromoActions.close(
                    locator.database(), date, promo,
                    BusinessDates.todayManila(locator.clock()),
                    locator.clock().nowManila().toInstant().toEpochMilli(),
                    cents);
            locator.executors().main().execute(() -> finished(result));
        });
    }

    private void finished(PromoActions.Result result) {
        saving = false;
        if (!isAdded()) {
            return;
        }
        done.setEnabled(true);
        if (result != null && result.ok()) {
            Fragment parent = getParentFragment();
            dismiss();
            if (parent instanceof DsrFragment) {
                ((DsrFragment) parent).onLinesChanged(getString(R.string.promo_closed, name));
            }
            return;
        }
        error.setVisibility(View.VISIBLE);
        error.setText(PromoActions.explain(requireContext(), result, PromoActions.CLOSE));
    }
}