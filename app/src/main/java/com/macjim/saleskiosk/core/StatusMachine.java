package com.macjim.saleskiosk.core;

/**
 * Allowed status changes for one promo on one business date.
 * Recon and submit screens call the same rules later. This class does not touch the database.
 */
public final class StatusMachine {

    public static final String OPEN = "OPEN";
    public static final String CLOSED = "CLOSED";
    public static final String AWAIT_RECON = "AWAIT_RECON";
    public static final String PENDING = "PENDING";
    public static final String SENT = "SENT";

    public static final String ERR_LOCKED = "locked";
    public static final String ERR_DATE = "date";
    public static final String ERR_LINES = "lines";
    public static final String ERR_STATUS = "status";
    public static final String ERR_OPEN = "open";
    public static final String ERR_BALANCE = "unbalanced";

    /** The fields a transition is allowed to change. */
    public static final class Day {
        public String status = OPEN;
        public boolean closed;
        public Long closedAt;
        public boolean dayOff;
        public Long reconCashCents;
        public Long reconCardCents;
        public Long manualTotalCents;
        public Long reconSavedAt;
        public boolean locked;
        public int lineCount;
        public long netCents;
        public String batchId;
        public Long sentAt;
        public Long serverTotalCents;
        public Integer serverQty;
    }

    private StatusMachine() {
    }

    public static boolean balanced(Day day) {
        if (day == null || day.reconCashCents == null) {
            return false;
        }
        long total = day.manualTotalCents == null ? day.netCents : day.manualTotalCents;
        return day.reconCashCents == total;
    }

    /** OPEN with at least one line becomes CLOSED. Manual total must match system net in centavos. */
    public static String close(Day day, boolean dateEditable, long now, long manualTotalCents) {
        String blocked = editableOpen(day, dateEditable);
        if (blocked != null) {
            return blocked;
        }
        if (day.lineCount < 1) {
            return ERR_LINES;
        }
        if (manualTotalCents != day.netCents) {
            return ERR_BALANCE;
        }
        day.status = CLOSED;
        day.closed = true;
        day.closedAt = now;
        day.manualTotalCents = manualTotalCents;
        return null;
    }

    /** OPEN with at least one line becomes CLOSED using the computed net as manual total. */
    public static String close(Day day, boolean dateEditable, long now) {
        return close(day, dateEditable, now, day.netCents);
    }

    /** OPEN with no lines becomes a balanced day off, ready to submit. */
    public static String dayOff(Day day, boolean dateEditable, long now) {
        String blocked = editableOpen(day, dateEditable);
        if (blocked != null) {
            return blocked;
        }
        if (day.lineCount != 0) {
            return ERR_LINES;
        }
        day.status = AWAIT_RECON;
        day.closed = true;
        day.closedAt = now;
        day.dayOff = true;
        day.reconCashCents = 0L;
        day.reconCardCents = 0L;
        day.manualTotalCents = 0L;
        day.reconSavedAt = now;
        return null;
    }

    /** CLOSED or AWAIT_RECON returns to OPEN and drops close, day off, and recon. */
    public static String reopen(Day day, boolean dateEditable, boolean roomForLines) {
        if (day == null) {
            return ERR_STATUS;
        }
        if (!dateEditable) {
            return ERR_DATE;
        }
        if (locked(day)) {
            return ERR_LOCKED;
        }
        if (!CLOSED.equals(day.status) && !AWAIT_RECON.equals(day.status)) {
            return ERR_STATUS;
        }
        if (day.lineCount > 0 && !roomForLines) {
            return ERR_OPEN;
        }
        day.status = OPEN;
        day.closed = false;
        day.closedAt = null;
        day.dayOff = false;
        day.reconCashCents = null;
        day.reconCardCents = null;
        day.manualTotalCents = null;
        day.reconSavedAt = null;
        return null;
    }

    /** Stores cash recon from CLOSED (or day-off AWAIT_RECON legacy). Status stays CLOSED. */
    public static String saveRecon(Day day, long cashCents, long cardCents, long totalCents, long now) {
        if (day == null || locked(day)) {
            return day == null ? ERR_STATUS : ERR_LOCKED;
        }
        if (!CLOSED.equals(day.status) && !AWAIT_RECON.equals(day.status)) {
            return ERR_STATUS;
        }
        day.reconCashCents = cashCents;
        day.reconCardCents = cardCents == 0 ? 0L : cardCents;
        day.reconSavedAt = now;
        if (CLOSED.equals(day.status)) {
            day.closed = true;
        }
        return null;
    }

    /** Balanced CLOSED or AWAIT_RECON (legacy day off) can be sent. */
    public static String submit(Day day) {
        if (day == null || locked(day)) {
            return day == null ? ERR_STATUS : ERR_LOCKED;
        }
        if (!CLOSED.equals(day.status) && !AWAIT_RECON.equals(day.status)) {
            return ERR_STATUS;
        }
        if (!balanced(day)) {
            return ERR_BALANCE;
        }
        day.status = PENDING;
        return null;
    }

    public static String accepted(Day day, String batchId, long sentAt, Long serverTotal, Integer serverQty) {
        return markSent(day, batchId, sentAt, serverTotal, serverQty);
    }

    public static String duplicate(Day day, String batchId, long sentAt, Long serverTotal, Integer serverQty) {
        return markSent(day, batchId, sentAt, serverTotal, serverQty);
    }

    /** A 409 PROMO_LOCKED answer. Locked promos become SENT. The others return to AWAIT_RECON. */
    public static String promoLocked(Day day, boolean serverSaysLocked) {
        if (day == null) {
            return ERR_STATUS;
        }
        if (serverSaysLocked) {
            day.status = SENT;
            day.locked = true;
            day.closed = true;
            return null;
        }
        if (!PENDING.equals(day.status)) {
            return ERR_STATUS;
        }
        day.status = AWAIT_RECON;
        day.locked = false;
        return null;
    }

    /** A 422 leaves the promo PENDING until the user confirms Fix. */
    public static String rejected(Day day) {
        if (day == null || !PENDING.equals(day.status)) {
            return ERR_STATUS;
        }
        return null;
    }

    /** Fix after a 422. A line error goes back to OPEN. Anything else goes back to AWAIT_RECON. */
    public static String fix(Day day, boolean lineError) {
        if (day == null || !PENDING.equals(day.status)) {
            return ERR_STATUS;
        }
        day.locked = false;
        if (lineError) {
            day.status = OPEN;
            day.closed = false;
            day.closedAt = null;
            return null;
        }
        day.status = AWAIT_RECON;
        day.closed = true;
        return null;
    }

    /** The server unlocked a promo this phone already has as SENT. */
    public static String serverUnlock(Day day) {
        if (day == null || !SENT.equals(day.status)) {
            return ERR_STATUS;
        }
        day.status = OPEN;
        day.locked = false;
        day.closed = false;
        day.closedAt = null;
        return null;
    }

    /** The server says this promo is SENT and this phone does not. */
    public static String serverSent(Day day) {
        if (day == null) {
            return ERR_STATUS;
        }
        if (SENT.equals(day.status)) {
            day.locked = true;
            return null;
        }
        day.status = SENT;
        day.locked = true;
        day.closed = true;
        return null;
    }

    private static String markSent(Day day, String batchId, long sentAt, Long serverTotal, Integer serverQty) {
        if (day == null || !PENDING.equals(day.status)) {
            return ERR_STATUS;
        }
        day.status = SENT;
        day.locked = true;
        day.closed = true;
        day.batchId = batchId;
        day.sentAt = sentAt;
        day.serverTotalCents = serverTotal;
        day.serverQty = serverQty;
        return null;
    }

    private static String editableOpen(Day day, boolean dateEditable) {
        if (day == null) {
            return ERR_STATUS;
        }
        if (!dateEditable) {
            return ERR_DATE;
        }
        if (locked(day)) {
            return ERR_LOCKED;
        }
        if (!OPEN.equals(day.status)) {
            return ERR_STATUS;
        }
        return null;
    }

    private static boolean locked(Day day) {
        return day.locked || PENDING.equals(day.status) || SENT.equals(day.status);
    }

    private static long cents(Long value) {
        return value == null ? 0L : value;
    }
}
