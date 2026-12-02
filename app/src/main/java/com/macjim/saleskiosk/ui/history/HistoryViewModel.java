package com.macjim.saleskiosk.ui.history;

import androidx.lifecycle.ViewModel;

/** Remembers which week chip is selected. */
public class HistoryViewModel extends ViewModel {

    private String weekKey = "";

    public String weekKey() {
        return weekKey;
    }

    public void weekKey(String weekKey) {
        this.weekKey = weekKey == null ? "" : weekKey;
    }
}
