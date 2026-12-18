package com.macjim.saleskiosk.ui.dsr;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.core.Limits;
import com.macjim.saleskiosk.core.Money;
import com.macjim.saleskiosk.ui.common.BadgeKind;
import com.macjim.saleskiosk.ui.common.BadgeView;
import com.macjim.saleskiosk.ui.common.BaseSheet;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

/** Selectable business days or type YYYY-MM-DD. */
public class DatePickSheet extends BaseSheet {

    public interface Host {
        String storeCode();

        LocalDate selectedDate();

        List<DsrSnapshot.DateChoice> dateChoices();

        void onDateChosen(LocalDate date);
    }

    private LocalDate selected;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_date, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Host host = getParentFragment() instanceof Host ? (Host) getParentFragment() : null;
        if (host == null) {
            dismiss();
            return;
        }
        selected = host.selectedDate();
        TextView title = view.findViewById(R.id.date_title);
        String code = host.storeCode();
        title.setText(getString(R.string.pick_date, code == null || code.isEmpty() ? "—" : code));
        EditText typeField = view.findViewById(R.id.date_type);
        TextView typeError = view.findViewById(R.id.date_type_error);
        if (selected != null) {
            typeField.setText(selected.toString());
        }
        LinearLayout rows = view.findViewById(R.id.date_rows);
        List<DsrSnapshot.DateChoice> choices = host.dateChoices();
        if (choices != null) {
            for (DsrSnapshot.DateChoice choice : choices) {
                View row = LayoutInflater.from(requireContext()).inflate(R.layout.item_date_row, rows, false);
                TextView label = row.findViewById(R.id.date_label);
                BadgeView badge = row.findViewById(R.id.date_status);
                TextView summary = row.findViewById(R.id.date_summary);
                TextView counts = row.findViewById(R.id.date_counts);
                label.setText(choice.label);
                badge.setKind(choice.status);
                summary.setText(getString(R.string.kiosk_summary, Money.toDisplay(choice.netCents), choice.qty));
                counts.setText(choice.promoCounts);
                counts.setVisibility(choice.promoCounts == null || choice.promoCounts.isEmpty()
                        ? View.GONE : View.VISIBLE);
                paint(row, choice.date.equals(selected));
                row.setOnClickListener(v -> {
                    selected = choice.date;
                    typeField.setText(selected.toString());
                    typeError.setVisibility(View.GONE);
                    for (int i = 0; i < rows.getChildCount(); i++) {
                        View child = rows.getChildAt(i);
                        Object tag = child.getTag();
                        paint(child, tag instanceof LocalDate && tag.equals(selected));
                    }
                });
                row.setTag(choice.date);
                rows.addView(row);
            }
        }
        ((BadgeView) view.findViewById(R.id.legend_overdue)).setKind(BadgeKind.OVERDUE);
        ((BadgeView) view.findViewById(R.id.legend_awaiting)).setKind(BadgeKind.AWAITING_PORTAL_DATA);
        ((BadgeView) view.findViewById(R.id.legend_matched)).setKind(BadgeKind.MATCHED);
        ((BadgeView) view.findViewById(R.id.legend_matching)).setKind(BadgeKind.FOR_MATCHING);
        ((BadgeView) view.findViewById(R.id.legend_forced)).setKind(BadgeKind.FORCED_MATCHED);
        view.findViewById(R.id.date_done).setOnClickListener(v -> {
            LocalDate typed = resolveTyped(typeField.getText().toString(), host);
            if (typed == null) {
                typeError.setVisibility(View.VISIBLE);
                return;
            }
            host.onDateChosen(typed);
            dismiss();
        });
    }

    private LocalDate resolveTyped(String text, Host host) {
        LocalDate today = BusinessDates.todayManila(com.macjim.saleskiosk.ServiceLocator.get().clock());
        String trimmed = text == null ? "" : text.trim();
        if (!trimmed.isEmpty()) {
            try {
                LocalDate parsed = LocalDate.parse(trimmed);
                if (Limits.dateEditable(parsed, today)) {
                    return parsed;
                }
                return null;
            } catch (DateTimeParseException e) {
                return null;
            }
        }
        return selected;
    }

    private static void paint(View row, boolean selected) {
        row.setBackgroundColor(row.getContext().getColor(selected ? R.color.primary_blue_light : R.color.bg));
    }
}