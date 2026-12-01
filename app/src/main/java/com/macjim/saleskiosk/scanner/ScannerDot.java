package com.macjim.saleskiosk.scanner;

import android.content.res.ColorStateList;
import android.view.View;

import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LiveData;

import com.macjim.saleskiosk.R;

/** Paints the top-bar scanner dot from {@link ScannerDeviceTracker}. */
public final class ScannerDot {

    private ScannerDot() {
    }

    public static void watch(View dot, LiveData<ScannerDeviceTracker.ScannerState> state,
                             LifecycleOwner owner) {
        if (dot == null || state == null || owner == null) {
            return;
        }
        state.observe(owner, value -> apply(dot, value));
    }

    private static void apply(View dot, ScannerDeviceTracker.ScannerState value) {
        boolean on = value != null && value.connected;
        int color = ContextCompat.getColor(dot.getContext(),
                on ? R.color.green : R.color.text_secondary);
        dot.setBackgroundTintList(ColorStateList.valueOf(color));
        dot.setContentDescription(dot.getContext().getString(
                on ? R.string.scanner_on : R.string.scanner_off));
    }
}
