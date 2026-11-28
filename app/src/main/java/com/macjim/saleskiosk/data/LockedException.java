package com.macjim.saleskiosk.data;

/** A promo-day is PENDING or SENT and cannot be edited on the phone. */
public class LockedException extends RuntimeException {

    public LockedException(String message) {
        super(message);
    }
}
