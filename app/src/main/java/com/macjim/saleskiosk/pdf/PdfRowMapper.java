package com.macjim.saleskiosk.pdf;

import com.macjim.saleskiosk.core.LineCalculator;
import com.macjim.saleskiosk.core.Money;
import com.macjim.saleskiosk.sync.BatchBuilder;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Maps day sales into promo-grouped PDF rows:
 * PROMO, BARCODE, PRICE, DISC %, QTY, LINE TOTAL.
 */
public final class PdfRowMapper {

    public static final class Row {
        public final String promoName;
        public final String barcode;
        public final String price;
        public final int discountPct;
        public final int qty;
        public final long lineTotalCents;

        Row(String promoName, String barcode, String price, int discountPct, int qty, long lineTotalCents) {
            this.promoName = promoName;
            this.barcode = barcode;
            this.price = price;
            this.discountPct = discountPct;
            this.qty = qty;
            this.lineTotalCents = lineTotalCents;
        }
    }

    public static final class PromoTable {
        public final String promoName;
        public final String promoCode;
        public final List<Row> rows;
        public final int qty;
        public final long netCents;
        public final Long manualTotalCents;
        public final Long cashCents;

        PromoTable(String promoName, String promoCode, List<Row> rows, int qty, long netCents,
                   Long manualTotalCents, Long cashCents) {
            this.promoName = promoName;
            this.promoCode = promoCode;
            this.rows = rows;
            this.qty = qty;
            this.netCents = netCents;
            this.manualTotalCents = manualTotalCents;
            this.cashCents = cashCents;
        }
    }

    public static final class PromoTotal {
        public final String code;
        public final String name;
        public final int qty;
        public final long netCents;
        public final String text;

        PromoTotal(String code, String name, int qty, long netCents, String text) {
            this.code = code;
            this.name = name;
            this.qty = qty;
            this.netCents = netCents;
            this.text = text;
        }
    }

    public static final class Report {
        public final List<PromoTable> promos;
        public final List<PromoTotal> promoTotals;
        public final int lineCount;
        public final int qty;
        public final long netCents;
        public final long manualTotalCents;
        public final long cashCents;

        Report(List<PromoTable> promos, List<PromoTotal> promoTotals, int lineCount, int qty,
               long netCents, long manualTotalCents, long cashCents) {
            this.promos = promos;
            this.promoTotals = promoTotals;
            this.lineCount = lineCount;
            this.qty = qty;
            this.netCents = netCents;
            this.manualTotalCents = manualTotalCents;
            this.cashCents = cashCents;
        }
    }

    private PdfRowMapper() {
    }

    public static Report map(BatchBuilder.Input input, Map<String, String> promoNames) {
        return map(input, promoNames, null);
    }

    /** {@code brandNames} ignored; kept so older call sites compile. */
    public static Report map(BatchBuilder.Input input, Map<String, String> promoNames,
                             Map<String, String> brandNames) {
        List<BatchBuilder.PromoIn> promos = new ArrayList<>();
        if (input != null && input.promos != null) {
            promos.addAll(input.promos);
        }
        Collections.sort(promos, (left, right) -> {
            int order = Integer.compare(left.sortOrder, right.sortOrder);
            if (order != 0) {
                return order;
            }
            String leftCode = left.promoCode == null ? "" : left.promoCode;
            String rightCode = right.promoCode == null ? "" : right.promoCode;
            return leftCode.compareTo(rightCode);
        });

        List<PromoTable> tables = new ArrayList<>();
        List<PromoTotal> totals = new ArrayList<>();
        int lineCount = 0;
        int qtyTotal = 0;
        long netTotal = 0L;
        long manualTotal = 0L;
        long cashTotal = 0L;

        for (BatchBuilder.PromoIn promo : promos) {
            String code = promo.promoCode == null ? "" : promo.promoCode;
            String name = nameOf(promoNames, code);
            List<Row> rows = new ArrayList<>();
            int qty = 0;
            long net = 0L;
            List<BatchBuilder.LineIn> lines = new ArrayList<>(promo.lines);
            Collections.sort(lines, (left, right) -> Integer.compare(left.seq, right.seq));
            for (BatchBuilder.LineIn line : lines) {
                LineCalculator.Amounts amounts = LineCalculator.line(
                        line.unitPriceCents, line.qty, line.discountPct);
                qty += line.qty;
                net += amounts.netCents;
                rows.add(new Row(name,
                        line.barcode == null ? "" : line.barcode,
                        price(line.unitPriceCents),
                        line.discountPct,
                        line.qty,
                        amounts.netCents));
            }
            if (promo.manualTotalCents != null) {
                manualTotal += promo.manualTotalCents;
            }
            if (promo.reconCashCents != null) {
                cashTotal += promo.reconCashCents;
            }
            if (rows.isEmpty()) {
                continue;
            }
            tables.add(new PromoTable(name, code, rows, qty, net, promo.manualTotalCents, promo.reconCashCents));
            totals.add(new PromoTotal(code, name, qty, net,
                    name + " (" + code + ") \u2014 " + Money.toDisplay(net) + " \u00B7 Qty " + qty));
            lineCount += rows.size();
            qtyTotal += qty;
            netTotal += net;
        }
        return new Report(tables, totals, lineCount, qtyTotal, netTotal, manualTotal, cashTotal);
    }

    public static String price(long cents) {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.US);
        symbols.setDecimalSeparator('.');
        symbols.setGroupingSeparator(',');
        DecimalFormat format = new DecimalFormat("#,##0.00", symbols);
        return format.format(Money.fromCentavos(cents));
    }

    private static String nameOf(Map<String, String> names, String code) {
        if (names != null) {
            String name = names.get(code);
            if (name != null && !name.isEmpty()) {
                return name;
            }
        }
        return code;
    }
}
