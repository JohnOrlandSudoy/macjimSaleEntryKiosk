package com.macjim.saleskiosk.pdf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.macjim.saleskiosk.core.LineCalculator;
import com.macjim.saleskiosk.sync.BatchBuilder;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

public class PdfRowMapperTest {

    @Test
    public void rowsGroupByPromoWithV2ColumnsAndPhoneOnlyTotals() {
        BatchBuilder.Input input = new BatchBuilder.Input();
        BatchBuilder.PromoIn first = promo("P-014", 1, 499900L, 499900L);
        first.lines.add(line("bag", 1, "0000017799132", 499900L, 0));
        first.lines.add(line("wallet", 2, "0000017799001", 549900L, 10));
        BatchBuilder.PromoIn open = promo("P-021", 2, null, null);
        open.lines.add(line("note", 1, "0000001826920", 100000L, 0));
        input.promos.add(open);
        input.promos.add(first);

        PdfRowMapper.Report report = PdfRowMapper.map(input, names());

        assertEquals(2, report.promos.size());
        assertEquals("L.SABUS", report.promos.get(0).promoName);
        assertEquals("P-014", report.promos.get(0).promoCode);
        assertEquals(2, report.promos.get(0).rows.size());
        PdfRowMapper.Row firstRow = report.promos.get(0).rows.get(0);
        assertEquals("L.SABUS", firstRow.promoName);
        assertEquals("0000017799132", firstRow.barcode);
        assertEquals("4,999.00", firstRow.price);
        assertEquals(0, firstRow.discountPct);
        assertEquals(1, firstRow.qty);
        assertEquals(499900L, firstRow.lineTotalCents);

        PdfRowMapper.Row discounted = report.promos.get(0).rows.get(1);
        assertEquals(10, discounted.discountPct);
        assertEquals("5,499.00", discounted.price);

        assertEquals("AILEEN", report.promos.get(1).promoName);
        assertEquals(1, report.promos.get(1).rows.size());
        assertEquals("0000001826920", report.promos.get(1).rows.get(0).barcode);

        long discountedNet = LineCalculator.line(549900L, 1, 10).netCents;
        assertEquals(3, report.lineCount);
        assertEquals(3, report.qty);
        assertEquals(499900L + discountedNet + 100000L, report.netCents);
        assertEquals(499900L, report.manualTotalCents);
        assertEquals(499900L, report.cashCents);

        assertEquals(2, report.promoTotals.size());
        assertTrue(report.promoTotals.get(0).text.contains("L.SABUS"));
        assertTrue(report.promoTotals.get(0).text.contains("Qty 2"));
    }

    private static Map<String, String> names() {
        Map<String, String> names = new HashMap<>();
        names.put("P-014", "L.SABUS");
        names.put("P-021", "AILEEN");
        return names;
    }

    private static BatchBuilder.PromoIn promo(String code, int order, Long cash, Long manual) {
        BatchBuilder.PromoIn promo = new BatchBuilder.PromoIn();
        promo.promoCode = code;
        promo.sortOrder = order;
        promo.reconCashCents = cash;
        promo.manualTotalCents = manual;
        return promo;
    }

    private static BatchBuilder.LineIn line(String id, int seq, String barcode, long unit, int pct) {
        BatchBuilder.LineIn line = new BatchBuilder.LineIn();
        line.lineId = id;
        line.seq = seq;
        line.barcode = barcode;
        line.unitPriceCents = unit;
        line.qty = 1;
        line.discountPct = pct;
        return line;
    }
}