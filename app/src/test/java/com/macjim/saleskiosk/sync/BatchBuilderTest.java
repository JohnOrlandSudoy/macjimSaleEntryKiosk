package com.macjim.saleskiosk.sync;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.macjim.saleskiosk.core.BusinessDates;

import org.junit.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;

public class BatchBuilderTest {

    @Test
    public void goldenJsonMatchesTheSpecExample() throws Exception {
        assertEquals("2026-W48", BusinessDates.weekKey(LocalDate.of(2026, 11, 25)));
        BatchBuilder.Built built = BatchBuilder.build(example());
        String golden = read("batch_golden.json");
        JsonElement expected = JsonParser.parseString(golden);
        JsonElement actual = JsonParser.parseString(built.json);
        assertEquals(expected, actual);
        assertTrue(built.fixes.isEmpty());
        assertEquals(64, built.sha256.length());
        assertEquals(994810L, built.netCents);
        assertEquals(499900L, built.cashCents);
        assertEquals(494910L, built.cardCents);
        assertTrue(built.json.contains("\"category_name\":\"Bag\""));
        assertTrue(built.json.contains("\"category_name\":\"Wallet\""));
        assertTrue(built.json.contains("\"brand_code\":\"MCJIM\""));
        assertTrue(built.json.contains("\"brand_code\":\"MONTEGANI\""));
        assertTrue(built.json.contains("\"manual_total\":null"));
        assertTrue(built.json.contains("\"lines\":[]"));
    }

    @Test
    public void photoLinesUseTheOcrSource() {
        BatchBuilder.Input input = base();
        BatchBuilder.PromoIn promo = promo("P-014", 1, false);
        promo.lines.add(line("a", 1, "DSR_PHOTO", 1000L, 0, 1000L, 1000L));
        promo.lines.add(line("b", 2, "HANDWRITTEN_PHOTO", 2000L, 0, 2000L, 2000L));
        input.promos.add(promo);
        String json = BatchBuilder.build(input).json;
        assertTrue(json.contains("\"entry_method\":\"DSR_PHOTO\""));
        assertTrue(json.contains("\"entry_method\":\"HANDWRITTEN_PHOTO\""));
        assertTrue(json.contains("\"source\":\"ocr\""));
        assertEquals(BatchBuilder.OCR, BatchBuilder.lineSource("DSR_PHOTO"));
        assertEquals(BatchBuilder.SOURCE, BatchBuilder.lineSource("SCAN"));
    }

    @Test
    public void aStoredLineTotalThatDoesNotMatchIsRecomputed() {
        BatchBuilder.Input input = base();
        BatchBuilder.PromoIn promo = promo("P-014", 1, false);
        promo.lines.add(line("bad", 1, "MANUAL", 10000L, 10, 0L, 10000L));
        input.promos.add(promo);
        BatchBuilder.Built built = BatchBuilder.build(input);
        assertEquals(1, built.fixes.size());
        assertEquals("bad", built.fixes.get(0).lineId);
        assertEquals(1000L, built.fixes.get(0).discountCents);
        assertEquals(9000L, built.fixes.get(0).lineCents);
        assertTrue(built.json.contains("\"discount_amount\":\"10.00\""));
        assertTrue(built.json.contains("\"line_total\":\"90.00\""));
    }

    private static BatchBuilder.Input example() {
        BatchBuilder.Input input = base();
        input.idempotencyKey = "2f6c1b9e-8d0a-4f5e-b7c4-1e2a3b4c5d6e";
        input.submittedAt = at("2026-11-25T20:05:00");
        BatchBuilder.PromoIn first = promo("P-014", 1, false);
        first.closedAt = at("2026-11-25T19:58:40");
        first.reconCashCents = 499900L;
        first.reconCardCents = 494910L;
        BatchBuilder.LineIn bag = line("9a0e6b1c-5d2f-4c3a-8e71-2b9f0a1c3d4e", 1, "SCAN",
                499900L, 0, 0L, 499900L);
        bag.itemId = "itm_88213";
        bag.barcode = "0000017799132";
        bag.stockNo = "C-83-264AM";
        bag.itemName = "C-83-264AM - BR-LV/MED";
        bag.brandCode = "MCJIM";
        bag.categoryCode = "BAG";
        bag.categoryName = "Bag";
        bag.systemPriceCents = 499900L;
        bag.customerStatus = "NEW";
        bag.customerProfile = "M/45/self/seaman/fil";
        bag.createdAt = at("2026-11-25T14:02:11");
        bag.updatedAt = bag.createdAt;
        BatchBuilder.LineIn wallet = line("b1c2d3e4-0000-4a5b-9c8d-7e6f5a4b3c2d", 2, "MANUAL",
                549900L, 10, 54990L, 494910L);
        wallet.itemId = "itm_90117";
        wallet.barcode = "0000017800451";
        wallet.stockNo = "W-12-077";
        wallet.itemName = "W-12-077 - BLK";
        wallet.brandCode = "MONTEGANI";
        wallet.categoryCode = "WALLET";
        wallet.categoryName = "Wallet";
        wallet.systemPriceCents = 549900L;
        wallet.customerStatus = "OLD";
        wallet.customerProfile = "";
        wallet.createdAt = at("2026-11-25T16:40:03");
        wallet.updatedAt = at("2026-11-25T16:41:20");
        first.lines.add(bag);
        first.lines.add(wallet);
        BatchBuilder.PromoIn off = promo("P-030", 2, true);
        off.closedAt = at("2026-11-25T09:00:00");
        off.reconCashCents = 0L;
        off.reconCardCents = 0L;
        input.promos.add(off);
        input.promos.add(first);
        return input;
    }

    private static BatchBuilder.Input base() {
        BatchBuilder.Input input = new BatchBuilder.Input();
        input.idempotencyKey = "key";
        input.storeCode = "SJDM";
        input.businessDate = "2026-11-25";
        input.weekKey = "2026-W48";
        input.deviceId = "6b1f0c7e-3b8e-4a8b-9a63-0d5e5f2c9a11";
        input.appVersion = "3.0.0";
        input.cashierId = "C-01";
        input.submittedAt = at("2026-11-25T20:05:00");
        input.configVersion = 17;
        return input;
    }

    private static BatchBuilder.PromoIn promo(String code, int order, boolean dayOff) {
        BatchBuilder.PromoIn promo = new BatchBuilder.PromoIn();
        promo.promoCode = code;
        promo.sortOrder = order;
        promo.dayOff = dayOff;
        return promo;
    }

    private static BatchBuilder.LineIn line(String id, int seq, String entry, long unit, int pct,
                                            long discount, long total) {
        BatchBuilder.LineIn line = new BatchBuilder.LineIn();
        line.lineId = id;
        line.seq = seq;
        line.entryMethod = entry;
        line.unitPriceCents = unit;
        line.qty = 1;
        line.discountPct = pct;
        line.discountAmountCents = discount;
        line.lineTotalCents = total;
        line.customerStatus = "NEW";
        line.createdAt = at("2026-11-25T14:02:11");
        line.updatedAt = line.createdAt;
        return line;
    }

    private static long at(String local) {
        return LocalDateTime.parse(local).atZone(BusinessDates.MANILA).toInstant().toEpochMilli();
    }

    private static String read(String name) throws Exception {
        InputStream stream = BatchBuilderTest.class.getClassLoader().getResourceAsStream(name);
        if (stream == null) {
            throw new IllegalStateException(name);
        }
        return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
    }
}
