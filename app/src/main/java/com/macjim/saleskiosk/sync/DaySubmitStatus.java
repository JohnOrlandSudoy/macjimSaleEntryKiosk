package com.macjim.saleskiosk.sync;

/** Kiosk end-of-day submit state on {@code business_day.kiosk_submit_status}. */
public final class DaySubmitStatus {

    public static final String PENDING = "PENDING";
    public static final String SUBMITTED = "SUBMITTED";
    public static final String SUBMITTED_ELSEWHERE = "SUBMITTED_ELSEWHERE";
    public static final String REJECTED = "REJECTED";

    private DaySubmitStatus() {
    }

    public static boolean blocksResubmit(String status) {
        return PENDING.equals(status) || SUBMITTED.equals(status) || SUBMITTED_ELSEWHERE.equals(status);
    }

    public static boolean allowsSubmit(String status) {
        return status == null || status.isEmpty() || REJECTED.equals(status);
    }
}