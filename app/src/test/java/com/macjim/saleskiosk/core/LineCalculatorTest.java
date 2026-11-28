package com.macjim.saleskiosk.core;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;

public class LineCalculatorTest {

    @Test
    public void halfUpDiscountMatchesTheSpec() {
        LineCalculator.Amounts belt = LineCalculator.line(549900L, 1, 10);
        assertEquals(549900L, belt.grossCents);
        assertEquals(54990L, belt.discountCents);
        assertEquals(494910L, belt.netCents);

        LineCalculator.Amounts wallet = LineCalculator.line(199975L, 1, 10);
        assertEquals(199975L, wallet.grossCents);
        assertEquals(19998L, wallet.discountCents);
        assertEquals(179977L, wallet.netCents);

        LineCalculator.Amounts roundedDown = LineCalculator.line(199974L, 1, 10);
        assertEquals(19997L, roundedDown.discountCents);
    }

    @Test
    public void zeroDiscountKeepsTheFullAmount() {
        LineCalculator.Amounts line = LineCalculator.line(1000L, 3, 0);
        assertEquals(3000L, line.grossCents);
        assertEquals(0L, line.discountCents);
        assertEquals(3000L, line.netCents);
    }

    @Test
    public void sumUsesGrossDiscountAndNetSeparately() {
        LineCalculator.Amounts first = LineCalculator.line(549900L, 1, 10);
        LineCalculator.Amounts second = LineCalculator.line(199975L, 1, 10);
        LineCalculator.Amounts total = LineCalculator.sum(Arrays.asList(first, second));
        assertEquals(749875L, total.grossCents);
        assertEquals(74988L, total.discountCents);
        assertEquals(674887L, total.netCents);
    }
}
