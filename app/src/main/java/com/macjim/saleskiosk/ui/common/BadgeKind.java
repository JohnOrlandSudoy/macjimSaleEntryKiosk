package com.macjim.saleskiosk.ui.common;

import java.util.Locale;

/** Pill labels for promo status, day kiosk badges, and Joy portal day chips. */
public enum BadgeKind {
    OPEN("OPEN"),
    CLOSED("CLOSED"),
    AWAIT_RECON("AWAIT RECON"),
    PENDING("PENDING"),
    SENT("SENT"),
    PARTIAL("PARTIAL"),
    IN_PROGRESS("IN PROGRESS"),
    REJECTED("REJECTED"),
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
        if ("REJECTED".equals(status)) {
            return REJECTED;
        }
        return OPEN;
    }

    /**
     * Joy portal chip from day-statuses. Returns null when offline or the date was not returned
     * (caller must hide the chip — do not show NO DATA).
     */
    public static BadgeKind portalDay(String status, boolean online) {
        if (!online || status == null || status.isEmpty()) {
            return null;
        }
        String key = status.trim().toUpperCase(Locale.US)
                .replace('-', '_')
                .replace(' ', '_');
        if ("AWAITING_PORTAL_DATA".equals(key)) {
            return AWAITING_PORTAL_DATA;
        }
        if ("FOR_MATCHING".equals(key)) {
            return FOR_MATCHING;
        }
        if ("MATCHED".equals(key)) {
            return MATCHED;
        }
        if ("FORCED_MATCHED".equals(key)) {
            return FORCED_MATCHED;
        }
        return null;
    }

    /** @deprecated prefer {@link #portalDay}; kept for older call sites that show NO DATA. */
    @Deprecated
    public static BadgeKind day(String status, boolean online) {
        BadgeKind kind = portalDay(status, online);
        return kind == null ? NO_DATA : kind;
    }
}
