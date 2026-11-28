package com.macjim.saleskiosk.ui.common;

import java.util.Locale;

/** Two-letter mark for a promo display name. {@code L.SABUS} becomes {@code LS}. */
public final class Initials {

    private Initials() {
    }

    public static String of(String displayName) {
        if (displayName == null) {
            return "";
        }
        String trimmed = displayName.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        String[] parts = trimmed.split("[^A-Za-z]+");
        StringBuilder letters = new StringBuilder();
        int words = 0;
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            letters.append(Character.toUpperCase(part.charAt(0)));
            words++;
        }
        if (letters.length() == 0) {
            return "";
        }
        if (words == 1 && parts[0].length() >= 2) {
            return parts[0].substring(0, 2).toUpperCase(Locale.US);
        }
        int end = Math.min(2, letters.length());
        return letters.substring(0, end);
    }
}
