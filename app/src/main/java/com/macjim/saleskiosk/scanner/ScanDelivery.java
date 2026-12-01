package com.macjim.saleskiosk.scanner;

/** Where an accepted barcode goes. The activity applies this; tests cover the table. */
public final class ScanDelivery {

    public static final long HOLD_MS = 10_000L;

    public enum Place {
        LOCK,
        MASTER,
        NUMERIC,
        ADD,
        DSR,
        OTHER
    }

    public enum Action {
        SWALLOW,
        FILL,
        CONFIRM,
        OPEN,
        HOLD,
        IGNORE
    }

    private ScanDelivery() {
    }

    public static Action choose(Place place, boolean barcodeEmpty, boolean armed) {
        if (place == null) {
            return Action.IGNORE;
        }
        switch (place) {
            case LOCK:
            case MASTER:
            case NUMERIC:
                return Action.SWALLOW;
            case ADD:
                return barcodeEmpty ? Action.FILL : Action.CONFIRM;
            case DSR:
                return armed ? Action.OPEN : Action.HOLD;
            default:
                return Action.IGNORE;
        }
    }

    public static boolean held(long now, long until) {
        return now <= until;
    }
}
