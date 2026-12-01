package com.macjim.saleskiosk.scanner;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.view.InputDevice;

import org.junit.Test;

public class ScannerDeviceTrackerTest {

    @Test
    public void anyExternalKeyboardCountsUntilOneIsRemembered() {
        int keyboard = InputDevice.SOURCE_KEYBOARD;
        assertTrue(ScannerDeviceTracker.counts(false, true, keyboard, "eyoyo", ""));
        assertTrue(ScannerDeviceTracker.counts(false, true, keyboard, "eyoyo", null));
        assertFalse(ScannerDeviceTracker.counts(true, true, keyboard, "eyoyo", ""));
        assertFalse(ScannerDeviceTracker.counts(false, false, keyboard, "eyoyo", ""));
        assertFalse(ScannerDeviceTracker.counts(false, true, 0, "eyoyo", ""));
    }

    @Test
    public void aRememberedScannerIgnoresOtherKeyboards() {
        int keyboard = InputDevice.SOURCE_KEYBOARD;
        assertTrue(ScannerDeviceTracker.counts(false, true, keyboard, "eyoyo", "eyoyo"));
        assertFalse(ScannerDeviceTracker.counts(false, true, keyboard, "laptop", "eyoyo"));
    }
}
