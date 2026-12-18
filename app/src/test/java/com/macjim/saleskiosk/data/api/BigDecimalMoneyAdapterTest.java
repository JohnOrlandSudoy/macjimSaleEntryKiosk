package com.macjim.saleskiosk.data.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.macjim.saleskiosk.data.api.dto.ValidateSalesItemRequest;
import com.macjim.saleskiosk.data.api.dto.ValidateSalesRequest;

import org.junit.Test;

import java.math.BigDecimal;
import java.util.Collections;

public class BigDecimalMoneyAdapterTest {

    @Test
    public void manualPriceSerializesAsJsonNumberWithTwoDecimals() {
        ValidateSalesItemRequest item = new ValidateSalesItemRequest();
        item.promoCode = "188660";
        item.barcodeNo = "0000001826920";
        item.manualPrice = new BigDecimal("1999");
        item.qty = 1;
        item.discPct = 0;
        ValidateSalesRequest body = new ValidateSalesRequest();
        body.salesDate = "2026-11-29";
        body.storeCode = "SNE";
        body.items = Collections.singletonList(item);
        String json = ApiClient.gson().toJson(body);
        assertTrue(json.contains("\"manual_price\":1999.00"));
        assertFalse(json.contains("\"manual_price\":\"1999"));
    }

    @Test
    public void halfUpScale() {
        ValidateSalesItemRequest item = new ValidateSalesItemRequest();
        item.manualPrice = new BigDecimal("10.005");
        String json = ApiClient.gson().toJson(item);
        assertTrue(json.contains("\"manual_price\":10.01"));
        assertEquals(new BigDecimal("10.01"),
                ApiClient.gson().fromJson("{\"manual_price\":10.01}", ValidateSalesItemRequest.class).manualPrice);
    }
}
