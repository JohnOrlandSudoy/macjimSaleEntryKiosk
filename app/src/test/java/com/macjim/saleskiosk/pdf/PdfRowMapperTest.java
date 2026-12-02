package com.macjim.saleskiosk.pdf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.macjim.saleskiosk.core.Money;
import com.macjim.saleskiosk.sync.BatchBuilder;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

public class PdfRowMapperTest {

    @Test
    public void rowsGroupByBrandAndMatchTheBatch() {
        BatchBuilder.Input input = new BatchBuilder.Input();
        BatchBuilder.PromoIn first = promo("P-014", 1, false, 499900L, 494910L);
        first.lines.add(line("bag", 1, "MCJIM", "Bag", 499900L, 0, "C-83-264AM", "NEW",
                "M/45/self/seaman/fil"));
        first.lines.add(line("wallet", 2, "MONTEGANI", "Wallet", 549900L, 10, "W-12-077", "OLD", ""));
        BatchBuilder.PromoIn off = promo("P-030", 2, true, 0L, 0L);
        off.lines.add(line("stray", 1, "MCJIM", "Bag", 100000L, 0, "STRAY", "NEW", "nope"));
        BatchBuilder.PromoIn open = promo("P-021", 3, false, null, null);
        open.lines.add(line("note", 1, "MCJIM", "Handwritten belt", 100000L, 0, "HW-1", "NEW", "walk-in"));
        input.promos.add(open);
        input.promos.add(off);
        input.promos.add(first);

        PdfRowMapper.Report report = PdfRowMapper.map(input, names(), brands());
        BatchBuilder.Built built = BatchBuilder.build(input);

        assertEquals(2, report.brands.size());
        assertEquals("MCJIM", report.brands.get(0).brandName);
        assertEquals("MONTEGANI", report.brands.get(1).brandName);
        assertEquals(2, report.brands.get(0).rows.size());
        assertEquals("L.SABUS", report.brands.get(0).rows.get(0).promoName);
        assertEquals("Handwritten belt", report.brands.get(0).rows.get(1).category);
        assertEquals("AILEEN", report.brands.get(0).rows.get(1).promoName);
        assertEquals(1, report.brands.get(1).rows.size());
        assertEquals("5,499.00", report.brands.get(1).rows.get(0).price);
        assertEquals(10, report.brands.get(1).rows.get(0).discountPct);
        assertEquals("Old", report.brands.get(1).rows.get(0).customerStatus);
        assertEquals("New", report.brands.get(0).rows.get(0).customerStatus);
        assertFalse(containsStock(report, "STRAY"));

        assertEquals(3, report.promos.size());
        assertEquals("L.SABUS (P-014) \u2014 " + Money.toDisplay(994810L) + " \u00B7 Qty 2",
                report.promos.get(0).text);
        assertTrue(report.promos.get(1).dayOff);
        assertEquals("L.CRUZ (P-030) \u2014 DAY OFF \u2014 " + Money.toDisplay(0), report.promos.get(1).text);
        assertEquals(0, report.promos.get(1).qty);
        assertEquals(0L, report.promos.get(1).netCents);
        assertEquals("AILEEN", report.unreconciled.get(0));

        assertEquals(built.lineCount, report.lineCount);
        assertEquals(built.qty, report.qty);
        assertEquals(built.netCents, report.netCents);
        assertEquals(built.cashCents, report.cashCents);
        assertEquals(built.cardCents, report.cardCents);
        long brandNet = report.brands.get(0).netCents + report.brands.get(1).netCents;
        assertEquals(built.netCents, brandNet);
    }

    private static boolean containsStock(PdfRowMapper.Report report, String stock) {
        for (PdfRowMapper.BrandTable brand : report.brands) {
            for (PdfRowMapper.Row row : brand.rows) {
                if (stock.equals(row.stockNo)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Map<String, String> names() {
        Map<String, String> names = new HashMap<>();
        names.put("P-014", "L.SABUS");
        names.put("P-030", "L.CRUZ");
        names.put("P-021", "AILEEN");
        return names;
    }

    private static Map<String, String> brands() {
        Map<String, String> names = new HashMap<>();
        names.put("MCJIM", "MCJIM");
        names.put("MONTEGANI", "MONTEGANI");
        return names;
    }

    private static BatchBuilder.PromoIn promo(String code, int order, boolean dayOff, Long cash, Long card) {
        BatchBuilder.PromoIn promo = new BatchBuilder.PromoIn();
        promo.promoCode = code;
        promo.sortOrder = order;
        promo.dayOff = dayOff;
        promo.reconCashCents = cash;
        promo.reconCardCents = card;
        return promo;
    }

    private static BatchBuilder.LineIn line(String id, int seq, String brand, String category, long unit,
                                            int pct, String stock, String customer, String profile) {
        BatchBuilder.LineIn line = new BatchBuilder.LineIn();
        line.lineId = id;
        line.seq = seq;
        line.brandCode = brand;
        line.categoryName = category;
        line.unitPriceCents = unit;
        line.qty = 1;
        line.discountPct = pct;
        line.discountAmountCents = 0L;
        line.lineTotalCents = 1L;
        line.stockNo = stock;
        line.customerStatus = customer;
        line.customerProfile = profile;
        return line;
    }
}
