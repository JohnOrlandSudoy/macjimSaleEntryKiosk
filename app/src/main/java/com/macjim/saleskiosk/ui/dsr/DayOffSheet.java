package com.macjim.saleskiosk.ui.dsr;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.ui.common.BaseSheet;

/** Confirms a day off for a promo that has no lines. */
public class DayOffSheet extends BaseSheet {

    private static final String ARG_DATE = "date";
    private static final String ARG_PROMO = "promo";
    private static final String ARG_NAME = "name";

    public static DayOffSheet create(String date, String promoCode, String name) {
        DayOffSheet sheet = new DayOffSheet();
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
    private TextView error;
    private View done;
    private boolean saving;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_day_off, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Bundle args = getArguments();
        date = args == null ? "" : args.getString(ARG_DATE, "");
        promo = args == null ? "" : args.getString(ARG_PROMO, "");
        name = args == null ? "" : args.getString(ARG_NAME, "");
        TextView title = view.findViewById(R.id.day_off_title);
        title.setText(getString(R.string.day_off_title, name));
        error = view.findViewById(R.id.day_off_error);
        done = view.findViewById(R.id.day_off_done);
        view.findViewById(R.id.day_off_cancel).setOnClickListener(v -> dismiss());
        done.setOnClickListener(v -> save());
    }

    private void save() {
        if (saving) {
            return;
        }
        saving = true;
        done.setEnabled(false);
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            PromoActions.Result result = PromoActions.dayOff(
                    locator.database(), date, promo,
                    BusinessDates.todayManila(locator.clock()),
                    locator.clock().nowManila().toInstant().toEpochMilli());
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
                ((DsrFragment) parent).onLinesChanged(getString(R.string.promo_day_off_done, name));
            }
            return;
        }
        error.setVisibility(View.VISIBLE);
        error.setText(PromoActions.explain(requireContext(), result, PromoActions.DAY_OFF));
    }
}
