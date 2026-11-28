package com.macjim.saleskiosk.core;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Money is BigDecimal at scale 2, stored as centavos, shown and sent with 2 decimals.
 * Never use float or double.
 */
public final class Money {

    public static final BigDecimal MAX = new BigDecimal("999999.99");

    private static final Locale EN_PH = new Locale("en", "PH");

    private Money() {
    }

    /**
     * Digits with at most 2 decimal places. Rejects negatives, grouping commas,
     * 3 or more decimal places, and values above 999,999.99.
     */
    public static BigDecimal parse(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("empty money");
        }
        String text = raw.trim();
        if (text.isEmpty() || text.charAt(0) == '-' || text.charAt(0) == '+') {
            throw new IllegalArgumentException("invalid money");
        }
        int dot = text.indexOf('.');
        if (dot != text.lastIndexOf('.')) {
            throw new IllegalArgumentException("invalid money");
        }
        String whole = dot < 0 ? text : text.substring(0, dot);
        String fraction = dot < 0 ? "" : text.substring(dot + 1);
        if (whole.isEmpty() || !allDigits(whole) || !allDigits(fraction)) {
            throw new IllegalArgumentException("invalid money");
        }
        if (dot >= 0 && (fraction.length() < 1 || fraction.length() > 2)) {
            throw new IllegalArgumentException("invalid money");
        }
        BigDecimal value = new BigDecimal(text).setScale(2, RoundingMode.HALF_UP);
        if (value.compareTo(MAX) > 0) {
            throw new IllegalArgumentException("money above max");
        }
        return value;
    }

    public static long toCentavos(BigDecimal value) {
        if (value == null) {
            throw new IllegalArgumentException("null money");
        }
        BigDecimal scaled = value.setScale(2, RoundingMode.HALF_UP);
        if (scaled.signum() < 0 || scaled.compareTo(MAX) > 0) {
            throw new IllegalArgumentException("money out of range");
        }
        return scaled.movePointRight(2).longValueExact();
    }

    public static BigDecimal fromCentavos(long centavos) {
        if (centavos < 0) {
            throw new IllegalArgumentException("negative money");
        }
        return BigDecimal.valueOf(centavos, 2);
    }

    /** API JSON money: dot decimal, no grouping. Example {@code 4999.00}. */
    public static String toApi(long centavos) {
        return fromCentavos(centavos).toPlainString();
    }

    /** On-screen money: peso sign, en-PH grouping, always 2 decimals. */
    public static String toDisplay(long centavos) {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(EN_PH);
        symbols.setDecimalSeparator('.');
        symbols.setGroupingSeparator(',');
        DecimalFormat format = new DecimalFormat("#,##0.00", symbols);
        format.setRoundingMode(RoundingMode.HALF_UP);
        return "\u20B1" + format.format(fromCentavos(centavos));
    }

    private static boolean allDigits(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }
}
