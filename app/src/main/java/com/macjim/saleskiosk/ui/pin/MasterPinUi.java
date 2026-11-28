package com.macjim.saleskiosk.ui.pin;

/** Four master-PIN dots. Accepted stays on this sheet's caller; it does not unlock the kiosk. */
public final class MasterPinUi {

    public final int filled;
    public final String error;
    public final boolean checking;
    public final boolean storageError;
    public final boolean accepted;
    public final int shakes;

    public MasterPinUi(int filled, String error, boolean checking, boolean storageError,
                       boolean accepted, int shakes) {
        this.filled = filled;
        this.error = error;
        this.checking = checking;
        this.storageError = storageError;
        this.accepted = accepted;
        this.shakes = shakes;
    }

    public static MasterPinUi empty() {
        return new MasterPinUi(0, null, false, false, false, 0);
    }
}
