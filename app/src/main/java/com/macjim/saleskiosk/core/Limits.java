package com.macjim.saleskiosk.core;

import java.time.LocalDate;

/** Caps from the spec. A store config value above zero replaces the matching default. */
public final class Limits {

    public static final int MAX_PROMOS_ON_SCREEN = 8;
    public static final int MAX_LINES_PER_PROMO_DAY = 64;
    public static final int MAX_OPEN_ENTRIES = 40;
    public static final int EDITABLE_PAST_DAYS = 7;
    public static final int SEARCH_MIN_CHARS = 2;
    public static final int SEARCH_MAX_RESULTS = 20;
    public static final int CUSTOMER_PROFILE_MAX = 500;
    public static final long MAX_PRICE_CENTS = 99999999L;
    public static final int MANUAL_QTY_MAX = 99;
    public static final int SCAN_DEBOUNCE_MS = 400;
    public static final int SCAN_MAX_AVG_GAP_MS = 35;
    public static final int SCAN_MAX_GAP_MS = 80;
    public static final int SCAN_MIN_LEN = 4;

    private Limits() {
    }

    public static int promos(int configured) {
        return configured > 0 ? configured : MAX_PROMOS_ON_SCREEN;
    }

    public static int lines(int configured) {
        return configured > 0 ? configured : MAX_LINES_PER_PROMO_DAY;
    }

    public static int openEntries(int configured) {
        return configured > 0 ? configured : MAX_OPEN_ENTRIES;
    }

    public static int pastDays(int configured) {
        return configured > 0 ? configured : EDITABLE_PAST_DAYS;
    }

    /** Today through two calendar months back, inclusive. No future dates. */
    public static boolean dateEditable(LocalDate date, LocalDate today) {
        if (date == null || today == null) {
            return false;
        }
        return !date.isAfter(today) && !date.isBefore(today.minusMonths(2));
    }

    /** Same window as {@link #dateEditable(LocalDate, LocalDate)}; {@code pastDays} is ignored (A3). */
    public static boolean dateEditable(LocalDate date, LocalDate today, int pastDays) {
        return dateEditable(date, today);
    }

    /** The 64th line is allowed. The next one is not. */
    public static boolean canAddLine(int existingLines, int maxLines) {
        return existingLines < lines(maxLines);
    }

    /**
     * The open-entry cap counts OPEN promo-days that already have a line.
     * A promo that already has a line does not take a new slot.
     */
    public static boolean canOpenAnother(int openEntries, int maxOpen, boolean firstLine) {
        if (!firstLine) {
            return true;
        }
        return openEntries < Limits.openEntries(maxOpen);
    }

    public static boolean manualQty(int qty) {
        return qty >= 1 && qty <= MANUAL_QTY_MAX;
    }

    public static boolean searchReady(String query) {
        return query != null && query.trim().length() >= SEARCH_MIN_CHARS;
    }

    public static int[] discountOptions(String csv) {
        int[] parsed = parse(csv);
        return parsed.length == 0 ? new int[] {0, 10, 20} : parsed;
    }

    private static int[] parse(String csv) {
        if (csv == null || csv.trim().isEmpty()) {
            return new int[0];
        }
        String[] parts = csv.split(",");
        int[] values = new int[parts.length];
        int count = 0;
        for (String part : parts) {
            try {
                values[count] = Integer.parseInt(part.trim());
                count++;
            } catch (NumberFormatException ignored) {
                // Skip a bad token and keep the rest.
            }
        }
        if (count == parts.length) {
            return values;
        }
        int[] trimmed = new int[count];
        System.arraycopy(values, 0, trimmed, 0, count);
        return trimmed;
    }
}
