package com.macjim.saleskiosk.ui.dsr;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.macjim.saleskiosk.R;
import com.macjim.saleskiosk.ui.common.BaseSheet;

/** Search the configured store. A different code than the registered one is refused. */
public class StoreSheet extends BaseSheet {

    public interface Host {
        String storeCode();

        String storeName();
    }

    private String chosen = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_store, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Host host = getParentFragment() instanceof Host ? (Host) getParentFragment() : null;
        if (host == null) {
            dismiss();
            return;
        }
        String code = host.storeCode() == null ? "" : host.storeCode();
        String name = host.storeName() == null ? "" : host.storeName();
        chosen = code;
        EditText search = view.findViewById(R.id.store_search);
        LinearLayout rows = view.findViewById(R.id.store_rows);
        TextView empty = view.findViewById(R.id.store_empty);
        TextView error = view.findViewById(R.id.store_error);
        Runnable fill = () -> {
            rows.removeAllViews();
            boolean match = !code.isEmpty() && DsrRules.storeMatches(search.getText().toString(), code, name);
            empty.setVisibility(match ? View.GONE : View.VISIBLE);
            if (!match) {
                return;
            }
            View row = LayoutInflater.from(requireContext()).inflate(R.layout.item_store_row, rows, false);
            ((TextView) row.findViewById(R.id.store_row_code)).setText(code);
            ((TextView) row.findViewById(R.id.store_row_name)).setText(name);
            row.setBackgroundColor(requireContext().getColor(R.color.primary_blue_light));
            row.setOnClickListener(v -> {
                chosen = code;
                error.setVisibility(View.GONE);
            });
            rows.addView(row);
        };
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                fill.run();
            }
        });
        fill.run();
        view.findViewById(R.id.store_done).setOnClickListener(v -> {
            String block = DsrRules.wrongStore(code, chosen);
            if (block != null) {
                error.setText(block);
                error.setVisibility(View.VISIBLE);
                return;
            }
            dismiss();
        });
    }
}
