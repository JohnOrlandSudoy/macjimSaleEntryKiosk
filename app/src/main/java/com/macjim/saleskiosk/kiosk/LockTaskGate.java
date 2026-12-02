package com.macjim.saleskiosk.kiosk;

/** When lock task may start. The activity still performs the start. */
public final class LockTaskGate {

    private LockTaskGate() {
    }

    /** False during maintenance, while already locked, or while the keyguard is showing. */
    public static boolean shouldStart(boolean maintenance, boolean alreadyLocked, boolean keyguardShowing) {
        return !maintenance && !alreadyLocked && !keyguardShowing;
    }

    /** Device owner with the package allow-listed is full lock task. Anything else is screen pinning. */
    public static boolean fullLock(boolean deviceOwner, boolean permitted) {
        return deviceOwner && permitted;
    }
}
