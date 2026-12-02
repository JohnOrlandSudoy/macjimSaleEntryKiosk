package com.macjim.saleskiosk.ui.settings;

import android.content.pm.ApplicationInfo;

import com.macjim.saleskiosk.core.Hashing;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;

import java.util.ArrayList;
import java.util.List;

/** Checks for the settings screen. No network and no PIN is stored here. */
public final class SettingsRules {

    public static final long IDLE_EXIT_MS = 120_000L;
    public static final long MAINTENANCE_MS = 300_000L;
    public static final int SHOWN_PROMOS = 8;

    private SettingsRules() {
    }

    /** Last two characters stay visible. An empty token is not registered. */
    public static String maskToken(String token) {
        if (token == null || token.trim().isEmpty()) {
            return "";
        }
        String value = token.trim();
        String tail = value.length() <= 2 ? value : value.substring(value.length() - 2);
        return "••••" + tail;
    }

    /** Live and this client both require https. A trailing slash is added. */
    public static String baseUrl(String raw, boolean live) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || !trimmed.startsWith("https://")) {
            return null;
        }
        if (live && trimmed.startsWith("http://")) {
            return null;
        }
        return trimmed.endsWith("/") ? trimmed : trimmed + "/";
    }

    public static boolean pairingCode(String code) {
        return code != null && code.matches("[0-9]{6}");
    }

    /** Null when the pasted token can be stored. The value itself is not logged. */
    public static String pastedToken(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || trimmed.indexOf('•') >= 0 || trimmed.indexOf(' ') >= 0) {
            return null;
        }
        return trimmed;
    }

    /** {@code digits} or {@code mismatch}. Null when the three entries are usable. */
    public static String pinProblem(String oldPin, String next, String confirm) {
        if (!four(oldPin) || !four(next) || !four(confirm)) {
            return "digits";
        }
        if (!next.equals(confirm)) {
            return "mismatch";
        }
        return null;
    }

    public static boolean differentPins(String systemPin, String masterPin) {
        return four(systemPin) && four(masterPin) && !systemPin.equals(masterPin);
    }

    public static boolean defaultsInUse(String systemSalt, String systemHash, String masterSalt,
                                        String masterHash, int iterations) {
        if (systemSalt == null || systemHash == null || masterSalt == null || masterHash == null) {
            return false;
        }
        try {
            return Hashing.verify("1234", systemSalt, systemHash, iterations)
                    && Hashing.verify("9999", masterSalt, masterHash, iterations);
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static boolean storeEditable(boolean mockFlavor, boolean registered) {
        return mockFlavor || !registered;
    }

    /** Active promos in the order given, capped at eight. */
    public static List<PromoEntity> shownPromos(List<PromoEntity> promos) {
        List<PromoEntity> shown = new ArrayList<>();
        if (promos == null) {
            return shown;
        }
        for (PromoEntity promo : promos) {
            if (promo != null && promo.active) {
                shown.add(promo);
                if (shown.size() == SHOWN_PROMOS) {
                    break;
                }
            }
        }
        return shown;
    }

    /** {@code range} or {@code order}. Null when dim is before lock, both from 10 to 3600. */
    public static String idle(int dimSec, int lockSec) {
        if (dimSec < 10 || dimSec > 3600 || lockSec < 10 || lockSec > 3600) {
            return "range";
        }
        if (dimSec >= lockSec) {
            return "order";
        }
        return null;
    }

    public static boolean maintenanceActive(long now, long until) {
        return until > now;
    }

    public static boolean canRemoveOwner(boolean debugBuild, int applicationFlags) {
        return debugBuild || (applicationFlags & ApplicationInfo.FLAG_TEST_ONLY) != 0;
    }

    private static boolean four(String pin) {
        return pin != null && pin.matches("[0-9]{4}");
    }
}
