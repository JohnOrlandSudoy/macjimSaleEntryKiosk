package com.macjim.saleskiosk.ui.dsr;

import androidx.lifecycle.ViewModel;

/** Remembers which daily-sales tab is open across a rotation. */
public class DsrViewModel extends ViewModel {

    public static final int INPUT = 0;
    public static final int PROMO = 1;
    public static final int RECON = 2;

    private int tab = INPUT;

    public int tab() {
        return tab;
    }

    public void tab(int tab) {
        this.tab = tab;
    }
}
