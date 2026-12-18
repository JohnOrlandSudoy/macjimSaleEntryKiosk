package com.macjim.saleskiosk.ui.recon;

/** What the recon screen may include and when Submit turns on. */
public final class ReconRules {

    public static final String GREY = "grey";
    public static final String GREEN = "green";
    public static final String RED = "red";
    public static final String CLOSE_FIRST = "close_first";
    public static final String BLOCKED = "blocked";

    private ReconRules() {
    }

    public static boolean ready(String status, long totalCents, Long cashCents) {
        return "CLOSED".equals(status) && balanced(totalCents, cashCents);
    }

    /** Match when typed cash equals the promo total in centavos. */
    public static boolean balanced(long totalCents, Long cashCents) {
        if (cashCents == null) {
            return false;
        }
        return cashCents == totalCents;
    }

    public static long difference(long totalCents, Long cashCents) {
        long cash = cashCents == null ? 0L : cashCents;
        long diff = totalCents - cash;
        return diff < 0 ? -diff : diff;
    }

    /** Null when the row can open the recon sheet. */
    public static String editBlock(String status) {
        if ("OPEN".equals(status)) {
            return CLOSE_FIRST;
        }
        if ("CLOSED".equals(status)) {
            return null;
        }
        return BLOCKED;
    }

    public static String grossBorder(Long portalCents, Integer portalQty, long kioskCents, long kioskQty) {
        if (portalCents == null || portalQty == null) {
            return GREY;
        }
        if (portalCents == kioskCents && portalQty == kioskQty) {
            return GREEN;
        }
        return RED;
    }

    public static boolean canSubmit(int includedReady, boolean cashierSelected, boolean deviceRegistered) {
        return includedReady > 0 && deviceRegistered;
    }
}
