package com.macjim.saleskiosk.sync;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.macjim.saleskiosk.data.db.entity.SaleLineEntity;

import org.junit.Test;

import java.util.Arrays;

public class DayBatchBuilderTest {

    @Test
    public void goldenJsonHasAllowedFieldsOnlyAndQtyOne() {
        SaleLineEntity line = new SaleLineEntity();
        line.promoCode = "188660";
        line.barcode = "0000001826920";
        line.unitPriceCents = 199900L;
        line.discountPct = 10;
        line.lineTotalCents = 179910L;
        line.seq = 1;
        DayBatchBuilder.Built built = DayBatchBuilder.build("SNE", "2026-11-29", Arrays.asList(line));
        JsonObject root = JsonParser.parseString(built.json).getAsJsonObject();
        assertEquals(3, root.size());
        assertTrue(root.has("sales_date"));
        assertTrue(root.has("store_code"));
        assertTrue(root.has("items"));
        assertFalse(root.has("cashier_id"));
        assertFalse(root.has("customer_info"));
        JsonArray items = root.getAsJsonArray("items");
        assertEquals(1, items.size());
        JsonObject item = items.get(0).getAsJsonObject();
        assertEquals(5, item.size());
        assertTrue(item.has("promo_code"));
        assertTrue(item.has("barcode_no"));
        assertTrue(item.has("manual_price"));
        assertTrue(item.has("qty"));
        assertTrue(item.has("disc_pct"));
        assertFalse(item.has("customer_info"));
        assertEquals(1, item.get("qty").getAsInt());
        assertEquals(64, built.sha256.length());
    }
}