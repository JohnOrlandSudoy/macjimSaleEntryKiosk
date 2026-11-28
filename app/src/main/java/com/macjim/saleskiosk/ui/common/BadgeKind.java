package com.macjim.saleskiosk.ui.common;

/** Pill labels for promo status, role, and the date legend. */
public enum BadgeKind {
    OPEN("OPEN"),
    CLOSED("CLOSED"),
    AWAIT_RECON("AWAIT RECON"),
    PENDING("PENDING"),
    SENT("SENT"),
    DAY_OFF("DAY OFF"),
    ROLE(""),
    OVERDUE("OVERDUE"),
    AWAITING_PORTAL_DATA("AWAITING PORTAL DATA"),
    MATCHED("MATCHED"),
    FOR_MATCHING("FOR MATCHING"),
    FORCED_MATCHED("FORCED MATCHED"),
    NO_DATA("NO DATA");

    public final String label;

    BadgeKind(String label) {
        this.label = label;
    }

    public static BadgeKind promo(String status, boolean dayOff) {
        if (dayOff) {
            return DAY_OFF;
        }
        if ("CLOSED".equals(status)) {
            return CLOSED;
        }
        if ("AWAIT_RECON".equals(status)) {
            return AWAIT_RECON;
        }
        if ("PENDING".equals(status)) {
            return PENDING;
        }
        if ("SENT".equals(status)) {
            return SENT;
        }
        return OPEN;
    }

    /** Offline, or a day the server has not described, is NO DATA. */
    public static BadgeKind day(String status, boolean online) {
        if (!online || status == null || status.isEmpty()) {
            return NO_DATA;
        }
        for (BadgeKind kind : values()) {
            if (kind.name().equals(status)) {
                return kind;
            }
        }
        return NO_DATA;
    }
}
