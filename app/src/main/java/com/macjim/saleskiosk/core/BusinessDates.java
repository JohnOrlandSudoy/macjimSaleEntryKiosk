package com.macjim.saleskiosk.core;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Business dates are always Asia/Manila, even when the phone timezone is not. */
public final class BusinessDates {

    public static final ZoneId MANILA = ZoneId.of("Asia/Manila");

    private static final DateTimeFormatter LABEL =
            DateTimeFormatter.ofPattern("EEE \u00B7 MMM d, yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter HEADER =
            DateTimeFormatter.ofPattern("EEE, MMM d yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter ISO_OFFSET =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    private BusinessDates() {
    }

    public static LocalDate todayManila(AppClock clock) {
        return clock.nowManila().withZoneSameInstant(MANILA).toLocalDate();
    }

    /** Today first, then each day back through two calendar months. English labels. */
    public static List<SelectableDate> selectableDates(AppClock clock) {
        LocalDate today = todayManila(clock);
        LocalDate earliest = today.minusMonths(2);
        List<SelectableDate> dates = new ArrayList<>();
        for (LocalDate date = today; !date.isBefore(earliest); date = date.minusDays(1)) {
            dates.add(new SelectableDate(date, date.format(LABEL)));
        }
        return dates;
    }

    /** Daily Sales header. Example {@code Wed, Nov 25 2026}. */
    public static String headerLabel(LocalDate date) {
        return date.format(HEADER);
    }

    /** ISO week, Monday start. Example {@code 2026-W53}. */
    public static String weekKey(LocalDate date) {
        int year = date.get(IsoFields.WEEK_BASED_YEAR);
        int week = date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        return String.format(Locale.US, "%d-W%02d", year, week);
    }

    /** Monday of an ISO week key such as {@code 2026-W48}. Null when the key is not that shape. */
    public static LocalDate mondayOf(String weekKey) {
        if (weekKey == null) {
            return null;
        }
        int marker = weekKey.indexOf("-W");
        if (marker != 4 || marker + 2 >= weekKey.length()) {
            return null;
        }
        try {
            int year = Integer.parseInt(weekKey.substring(0, marker));
            int week = Integer.parseInt(weekKey.substring(marker + 2));
            return LocalDate.of(year, 6, 1)
                    .with(IsoFields.WEEK_BASED_YEAR, year)
                    .with(IsoFields.WEEK_OF_WEEK_BASED_YEAR, week)
                    .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Epoch millis as Manila local time with a numeric offset. */
    public static String isoOffset(long epochMs) {
        return Instant.ofEpochMilli(epochMs).atZone(MANILA).format(ISO_OFFSET);
    }

    public static final class SelectableDate {
        public final LocalDate date;
        public final String label;

        public SelectableDate(LocalDate date, String label) {
            this.date = date;
            this.label = label;
        }
    }
}
