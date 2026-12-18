package com.macjim.saleskiosk.ui.recon;

import com.macjim.saleskiosk.core.Limits;
import com.macjim.saleskiosk.core.StatusMachine;
import com.macjim.saleskiosk.data.db.PromoDayWithTotals;
import com.macjim.saleskiosk.sync.DaySubmitStatus;

import java.time.LocalDate;
import java.util.List;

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

  /** @deprecated day submit no longer needs cashier selection */
    public static boolean canSubmit(int includedReady, boolean cashierSelected, boolean deviceRegistered) {
        return canSubmitDay(includedReady, null, "", LocalDate.now(), null, deviceRegistered);
    }

    /** End-of-day submit for validate-sales (all promos with lines must be CLOSED and cash-matched). */
    public static boolean canSubmitDay(long lineCount, String kioskSubmitStatus, String dateIso,
                                       LocalDate today, List<PromoDayWithTotals> promos,
                                       boolean deviceRegistered) {
        if (!deviceRegistered || lineCount < 1) {
            return false;
        }
        if (!DaySubmitStatus.allowsSubmit(kioskSubmitStatus)) {
            return false;
        }
        LocalDate date;
        try {
            date = LocalDate.parse(dateIso);
        } catch (RuntimeException e) {
            return false;
        }
        if (!Limits.dateEditable(date, today)) {
            return false;
        }
        if (promos == null) {
            return false;
        }
        for (PromoDayWithTotals row : promos) {
            if (row.day == null || row.lineCount < 1) {
                continue;
            }
            if (!StatusMachine.CLOSED.equals(row.day.status)) {
                return false;
            }
            if (row.day.dayOff) {
                return false;
            }
            long total = row.day.manualTotalCents != null ? row.day.manualTotalCents : row.netCents;
            if (!balanced(total, row.day.reconCashCents)) {
                return false;
            }
        }
        return true;
    }
}
