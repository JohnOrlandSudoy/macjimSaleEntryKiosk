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

    public static boolean ready(String status, long totalCents, Long cashCents, Long cardCents) {
        return "AWAIT_RECON".equals(status) && balanced(totalCents, cashCents, cardCents);
    }

    public static boolean balanced(long totalCents, Long cashCents, Long cardCents) {
        if (cashCents == null || cardCents == null) {
            return false;
        }
        return cashCents + cardCents == totalCents;
    }

    public static long difference(long totalCents, Long cashCents, Long cardCents) {
        long cash = cashCents == null ? 0L : cashCents;
        long card = cardCents == null ? 0L : cardCents;
        long diff = totalCents - cash - card;
        return diff < 0 ? -diff : diff;
    }

    /** Null when the row can open the recon sheet. */
    public static String editBlock(String status) {
        if ("OPEN".equals(status)) {
            return CLOSE_FIRST;
        }
        if ("CLOSED".equals(status) || "AWAIT_RECON".equals(status)) {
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
        // Cashier chip removed in A2; the flag is ignored so older call sites still compile.
        return includedReady > 0 && deviceRegistered;
    }
}
