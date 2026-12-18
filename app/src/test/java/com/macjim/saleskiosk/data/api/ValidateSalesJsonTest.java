package com.macjim.saleskiosk.data.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.macjim.saleskiosk.data.api.dto.ValidateSalesItemRequest;
import com.macjim.saleskiosk.data.api.dto.ValidateSalesRequest;

import org.junit.Test;

import java.math.BigDecimal;
import java.util.Collections;

public class ValidateSalesJsonTest {

    @Test
    public void requestContainsOnlyAllowedFields() {
        ValidateSalesItemRequest item = new ValidateSalesItemRequest();
        item.promoCode = "188660";
        item.barcodeNo = "0000001826920";
        item.manualPrice = new BigDecimal("1999.00");
        item.qty = 1;
        item.discPct = 10;
        item.customerInfo = "M/45/self";
        ValidateSalesRequest body = new ValidateSalesRequest();
        body.salesDate = "2026-11-29";
        body.storeCode = "SNE";
        body.items = Collections.singletonList(item);
        JsonObject root = JsonParser.parseString(ApiClient.gson().toJson(body)).getAsJsonObject();
        assertEquals(3, root.size());
        assertTrue(root.has("sales_date"));
        assertTrue(root.has("store_code"));
        assertTrue(root.has("items"));
        assertFalse(root.has("cashier_id"));
        assertFalse(root.has("device_id"));
        assertFalse(root.has("idempotency_key"));
        JsonObject line = root.getAsJsonArray("items").get(0).getAsJsonObject();
        assertTrue(line.has("promo_code"));
        assertTrue(line.has("barcode_no"));
        assertTrue(line.has("manual_price"));
        assertTrue(line.has("qty"));
        assertTrue(line.has("disc_pct"));
        assertTrue(line.has("customer_info"));
        assertFalse(line.has("stock_no"));
        assertFalse(line.has("brand_code"));
        assertFalse(line.has("system_price"));
        assertFalse(line.has("item_name"));
    }
}
