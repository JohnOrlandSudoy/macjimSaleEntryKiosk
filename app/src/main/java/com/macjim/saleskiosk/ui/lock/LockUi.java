package com.macjim.saleskiosk.ui.lock;

public final class LockUi {

    public final int filled;
    public final String error;
    public final boolean checking;
    public final boolean storageError;
    public final boolean unlocked;
    public final int shakes;

    public LockUi(int filled, String error, boolean checking, boolean storageError,
                   boolean unlocked, int shakes) {
        this.filled = filled;
        this.error = error;
        this.checking = checking;
        this.storageError = storageError;
        this.unlocked = unlocked;
        this.shakes = shakes;
    }

    public static LockUi empty() {
        return new LockUi(0, null, false, false, false, 0);
    }
}
