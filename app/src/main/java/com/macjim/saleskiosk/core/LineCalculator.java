package com.macjim.saleskiosk.core;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Line money. Discount is {@code round(unit × qty × pct / 100, 2, HALF_UP)}.
 * Line total is unit × qty minus that discount. Never uses float or double.
 */
public final class LineCalculator {

    private LineCalculator() {
    }

    public static final class Amounts {
        public final long grossCents;
        public final long discountCents;
        public final long netCents;

        public Amounts(long grossCents, long discountCents, long netCents) {
            this.grossCents = grossCents;
            this.discountCents = discountCents;
            this.netCents = netCents;
        }
    }

    public static Amounts line(long unitCents, int qty, int discountPct) {
        if (unitCents < 0 || qty < 0 || discountPct < 0 || discountPct > 100) {
            throw new IllegalArgumentException("bad line");
        }
        BigDecimal unit = Money.fromCentavos(unitCents);
        BigDecimal gross = unit.multiply(BigDecimal.valueOf(qty));
        BigDecimal discount = gross.multiply(BigDecimal.valueOf(discountPct))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal net = gross.subtract(discount).setScale(2, RoundingMode.HALF_UP);
        if (net.signum() < 0) {
            net = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            discount = gross.setScale(2, RoundingMode.HALF_UP);
        }
        return new Amounts(Money.toCentavos(gross), Money.toCentavos(discount), Money.toCentavos(net));
    }

    /** Gross is the sum of unit×qty, discount the sum of line discounts, net the sum of line totals. */
    public static Amounts sum(List<Amounts> lines) {
        long gross = 0L;
        long discount = 0L;
        long net = 0L;
        if (lines != null) {
            for (Amounts line : lines) {
                if (line == null) {
                    continue;
                }
                gross += line.grossCents;
                discount += line.discountCents;
                net += line.netCents;
            }
        }
        return new Amounts(gross, discount, net);
    }
}
