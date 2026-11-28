package com.macjim.saleskiosk.core;

import org.junit.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

public class MoneyTest {

    @Test
    public void parseKeepsTwoDecimals() {
        assertEquals(0, new BigDecimal("1999.75").compareTo(Money.parse("1999.75")));
        assertEquals("1999.75", Money.toApi(Money.toCentavos(Money.parse("1999.75"))));
    }

    @Test
    public void centavoRoundTrip() {
        long cents = Money.toCentavos(Money.parse("4999.00"));
        assertEquals(499900L, cents);
        assertEquals("4999.00", Money.toApi(cents));
        assertEquals(0, Money.parse("4999.00").compareTo(Money.fromCentavos(cents)));
    }

    @Test
    public void displayUsesPesoAndTwoDecimals() {
        assertEquals("\u20B14,999.00", Money.toDisplay(Money.toCentavos(Money.parse("4999"))));
        assertEquals("\u20B11,999.75", Money.toDisplay(199975L));
    }

    @Test
    public void halfUpDiscount() {
        BigDecimal tenPercentOf5499 = new BigDecimal("5499.00")
                .multiply(new BigDecimal("10"))
                .divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP);
        assertEquals("549.90", Money.toApi(Money.toCentavos(tenPercentOf5499)));

        BigDecimal tenPercentOf1999_75 = new BigDecimal("1999.75")
                .multiply(new BigDecimal("10"))
                .divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP);
        assertEquals("199.98", Money.toApi(Money.toCentavos(tenPercentOf1999_75)));
    }

    @Test
    public void rejectsThreeDecimalsNegativesAndAboveMax() {
        assertRejected("1999.750");
        assertRejected("-1.00");
        assertRejected("-0.01");
        assertRejected("1000000.00");
        assertRejected("999999.995");
        assertRejected("");
        assertRejected("1,999.75");
        assertEquals(0, new BigDecimal("999999.99").compareTo(Money.parse("999999.99")));
    }

    private static void assertRejected(String raw) {
        try {
            Money.parse(raw);
            fail("expected reject: " + raw);
        } catch (IllegalArgumentException expected) {
            // rejected
        }
    }
}
