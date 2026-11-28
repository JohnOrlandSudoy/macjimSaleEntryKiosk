package com.macjim.saleskiosk.ui.dsr;

import com.macjim.saleskiosk.ServiceLocator;
import com.macjim.saleskiosk.core.Limits;
import com.macjim.saleskiosk.core.Result;
import com.macjim.saleskiosk.data.db.entity.ItemEntity;

import java.util.Collections;
import java.util.List;

/** Local item search, with one online lookup when the barcode is not on the phone. */
final class LineSearch {

    private int generation;

    void query(LineSheetController ui, boolean online) {
        int gen = ++generation;
        String barcode = ui.barcodeText().trim();
        String typed = ui.searchText().trim();
        final String query;
        final boolean fromBarcode;
        if (typed.length() >= Limits.SEARCH_MIN_CHARS) {
            query = typed;
            fromBarcode = false;
        } else if (!barcode.isEmpty() && typed.isEmpty()) {
            query = barcode;
            fromBarcode = true;
        } else {
            ui.showSuggestions(Collections.emptyList());
            ui.showLookup(false, false);
            return;
        }
        ServiceLocator locator = ServiceLocator.get();
        locator.executors().diskIO().execute(() -> {
            List<ItemEntity> rows;
            try {
                rows = locator.database().itemDao().search(query, Limits.SEARCH_MAX_RESULTS);
            } catch (RuntimeException e) {
                rows = Collections.emptyList();
            }
            if ((rows == null || rows.isEmpty()) && fromBarcode && online
                    && barcode.length() >= Limits.SCAN_MIN_LEN) {
                Result<ItemEntity> looked = locator.items().lookup(barcode);
                if (looked.isOk() && looked.value != null) {
                    rows = Collections.singletonList(looked.value);
                }
            }
            List<ItemEntity> found = rows == null ? Collections.emptyList() : rows;
            boolean unmatchedBarcode = found.isEmpty() && fromBarcode;
            locator.executors().main().execute(() -> {
                if (gen != generation || ui.form() == null) {
                    return;
                }
                ui.showSuggestions(found);
                String itemId = ui.form().itemId;
                boolean unknown = unmatchedBarcode && (itemId == null || itemId.isEmpty());
                ui.showLookup(found.isEmpty(), unknown);
            });
        });
    }
}
