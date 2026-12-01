package com.macjim.saleskiosk.scanner;

/** A screen that can take a barcode the router already accepted. */
public interface ScanListener {
    void onScan(String code);
}
