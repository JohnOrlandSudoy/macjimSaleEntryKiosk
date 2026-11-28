package com.macjim.saleskiosk.ui.dsr;

import com.macjim.saleskiosk.core.Limits;

import java.util.List;
import java.util.Locale;

/** What the daily sales list shows. Close, day off, and recon come later. */
public final class DsrRules {

    public enum Border {
        NONE, GREEN, YELLOW
    }

    public static final class Actions {
        public final boolean addItem;
        public final boolean close;
        public final boolean dayOff;
        public final boolean reopen;
        public final boolean locked;
        public final Border border;

        public Actions(boolean addItem, boolean close, boolean dayOff, boolean reopen,
                       boolean locked, Border border) {
            this.addItem = addItem;
            this.close = close;
            this.dayOff = dayOff;
            this.reopen = reopen;
            this.locked = locked;
            this.border = border;
        }
    }

    private static final String[] COUNT_KEYS = {"OPEN", "CLOSED", "AWAIT_RECON", "PENDING", "SENT"};
    private static final String[] COUNT_LABELS = {"OPEN", "CLOSED", "AWAIT RECON", "PENDING", "SENT"};

    private DsrRules() {
    }

    public static boolean shown(boolean pinned, boolean dayOff, int lineCount, String status) {
        if (pinned || dayOff || lineCount > 0) {
            return true;
        }
        return "SENT".equals(status) || "PENDING".equals(status)
                || "CLOSED".equals(status) || "AWAIT_RECON".equals(status);
    }

    public static Actions actions(String status, int lineCount) {
        if ("SENT".equals(status)) {
            return new Actions(false, false, false, false, true, Border.GREEN);
        }
        if ("PENDING".equals(status)) {
            return new Actions(false, false, false, false, true, Border.YELLOW);
        }
        if ("CLOSED".equals(status) || "AWAIT_RECON".equals(status)) {
            return new Actions(true, false, false, true, false, Border.NONE);
        }
        if (lineCount > 0) {
            return new Actions(true, true, false, false, false, Border.NONE);
        }
        return new Actions(true, false, true, false, false, Border.NONE);
    }

    public static long shownCents(int lineCount, long lineCents, Long serverCents) {
        if (lineCount > 0) {
            return lineCents;
        }
        return serverCents == null ? 0L : serverCents;
    }

    public static long shownQty(int lineCount, long lineQty, Integer serverQty) {
        if (lineCount > 0) {
            return lineQty;
        }
        return serverQty == null ? 0L : serverQty;
    }

    /**
     * Amount on one promo card. Hidden cards contribute nothing. A card with no local lines
     * uses the SENT/locked total saved by the pull. The day header and Pick Date add these up.
     */
    public static ShownMoney shownMoney(boolean pinned, boolean dayOff, int lineCount, String status,
                                        long lineCents, Long serverCents, long lineQty, Integer serverQty) {
        if (!shown(pinned, dayOff, lineCount, status)) {
            return new ShownMoney(false, 0L, 0L);
        }
        return new ShownMoney(true,
                shownCents(lineCount, lineCents, serverCents),
                shownQty(lineCount, lineQty, serverQty));
    }

    /** Sum of the cards on one day. Pick Date and the day header both use this. */
    public static ShownMoney dayTotal(List<ShownMoney> cards) {
        long cents = 0L;
        long qty = 0L;
        if (cards != null) {
            for (ShownMoney card : cards) {
                if (card != null && card.shown) {
                    cents += card.cents;
                    qty += card.qty;
                }
            }
        }
        return new ShownMoney(true, cents, qty);
    }

    public static final class ShownMoney {
        public final boolean shown;
        public final long cents;
        public final long qty;

        public ShownMoney(boolean shown, long cents, long qty) {
            this.shown = shown;
            this.cents = cents;
            this.qty = qty;
        }
    }

    public static boolean tooMany(int activePromos, int maxPromos) {
        return activePromos > Limits.promos(maxPromos);
    }

    public static String promoCounts(List<String> statuses) {
        int[] counts = new int[COUNT_KEYS.length];
        if (statuses != null) {
            for (String status : statuses) {
                for (int i = 0; i < COUNT_KEYS.length; i++) {
                    if (COUNT_KEYS[i].equals(status)) {
                        counts[i]++;
                    }
                }
            }
        }
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] == 0) {
                continue;
            }
            if (text.length() > 0) {
                text.append(" · ");
            }
            text.append(counts[i]).append(' ').append(COUNT_LABELS[i]);
        }
        return text.toString();
    }

    public static boolean storeMatches(String query, String code, String name) {
        if (query == null || query.trim().isEmpty()) {
            return true;
        }
        String needle = query.trim().toLowerCase(Locale.US);
        String codeText = code == null ? "" : code.toLowerCase(Locale.US);
        String nameText = name == null ? "" : name.toLowerCase(Locale.US);
        return codeText.contains(needle) || nameText.contains(needle);
    }

    /** Null when the choice is the registered store. */
    public static String wrongStore(String registered, String chosen) {
        if (chosen == null || chosen.isEmpty()) {
            return "Choose a store";
        }
        if (registered != null && !registered.isEmpty() && !registered.equals(chosen)) {
            return "This device is registered to " + registered;
        }
        return null;
    }
}
