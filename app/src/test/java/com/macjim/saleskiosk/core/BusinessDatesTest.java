package com.macjim.saleskiosk.core;

import org.junit.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;

public class BusinessDatesTest {

    @Test
    public void utcEveningIsNextManilaDay() {
        TimeZone original = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        try {
            Instant instant = Instant.parse("2026-11-25T17:00:00Z");
            AppClock clock = () -> instant.atZone(ZoneOffset.UTC);
            assertEquals(LocalDate.of(2026, 11, 26), BusinessDates.todayManila(clock));
            assertEquals(ZoneOffset.ofHours(8), new SystemAppClock().nowManila().getOffset());
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    public void selectableDatesAreEightEnglishLabels() {
        AppClock clock = () -> ZonedDateTime.of(2026, 11, 25, 10, 0, 0, 0, BusinessDates.MANILA);
        List<BusinessDates.SelectableDate> dates = BusinessDates.selectableDates(clock);
        assertEquals(8, dates.size());
        assertEquals(LocalDate.of(2026, 11, 25), dates.get(0).date);
        assertEquals("Wed \u00B7 Nov 25, 2026", dates.get(0).label);
        assertEquals(LocalDate.of(2026, 11, 18), dates.get(7).date);
        assertEquals("Wed \u00B7 Nov 18, 2026", dates.get(7).label);
    }

    @Test
    public void isoWeekAtYearEndAndSampleDate() {
        assertEquals("2026-W53", BusinessDates.weekKey(LocalDate.of(2026, 12, 31)));
        assertEquals("2026-W48", BusinessDates.weekKey(LocalDate.of(2026, 11, 25)));
    }

    @Test
    public void isoOffsetIsManila() {
        long epochMs = ZonedDateTime.of(2026, 11, 25, 20, 5, 0, 0, BusinessDates.MANILA)
                .toInstant()
                .toEpochMilli();
        assertEquals("2026-11-25T20:05:00+08:00", BusinessDates.isoOffset(epochMs));
    }
}
