package com.macjim.saleskiosk.ui.history;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.macjim.saleskiosk.KioskActivity;
import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ui.common.BaseSheet;

import java.time.LocalDate;

/** Read-only day. Daily Sales opens only while the date can still be edited. */
public class DayDetailSheet extends BaseSheet {

    private static final String ARG_TITLE = "title";
    private static final String ARG_BODY = "body";
    private static final String ARG_DATE = "date";
    private static final String ARG_OPEN = "open";

    public static DayDetailSheet create(String title, String body, String date, boolean openSales) {
        DayDetailSheet sheet = new DayDetailSheet();
        Bundle args = new Bundle();
        args.putString(ARG_TITLE, title);
        args.putString(ARG_BODY, body);
        args.putString(ARG_DATE, date);
        args.putBoolean(ARG_OPEN, openSales);
        sheet.setArguments(args);
        return sheet;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_day_detail, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Bundle args = getArguments();
        TextView title = view.findViewById(R.id.detail_title);
        TextView body = view.findViewById(R.id.detail_body);
        title.setText(args == null ? "" : args.getString(ARG_TITLE, ""));
        body.setText(args == null ? "" : args.getString(ARG_BODY, ""));
        View open = view.findViewById(R.id.detail_open);
        boolean canOpen = args != null && args.getBoolean(ARG_OPEN);
        open.setVisibility(canOpen ? View.VISIBLE : View.GONE);
        open.setOnClickListener(v -> {
            if (getActivity() instanceof KioskActivity && args != null) {
                ((KioskActivity) getActivity()).setSalesDate(LocalDate.parse(args.getString(ARG_DATE)));
                dismiss();
                ((KioskActivity) getActivity()).showDsr();
            }
        });
        view.findViewById(R.id.detail_close).setOnClickListener(v -> dismiss());
    }
}
