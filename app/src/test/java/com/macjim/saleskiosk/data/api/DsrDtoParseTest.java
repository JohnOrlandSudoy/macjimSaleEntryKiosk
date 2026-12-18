package com.macjim.saleskiosk.data.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.reflect.TypeToken;
import com.macjim.saleskiosk.data.api.dto.PromoListStoreDto;
import com.macjim.saleskiosk.data.api.dto.ValidateSalesResponse;

import org.junit.Test;

import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.util.List;

public class DsrDtoParseTest {

    @Test
    public void promoListParsesStagingShape() {
        String raw = "[{\"promo_assigned\":\"SNE\",\"promos\":["
                + "{\"promo_code\":\"188660\",\"promo_name\":\"R.SINAGOTE\",\"promo_position\":\"HEAD\"},"
                + "{\"promo_code\":\"188661\",\"promo_name\":\"J.DOE\",\"promo_position\":\"MEMBER\"}]}]";
        Type type = new TypeToken<List<PromoListStoreDto>>() {
        }.getType();
        List<PromoListStoreDto> stores = ApiClient.gson().fromJson(raw, type);
        assertEquals(1, stores.size());
        assertEquals("SNE", stores.get(0).promoAssigned);
        assertEquals("188660", stores.get(0).promos.get(0).promoCode);
        assertEquals("HEAD", stores.get(0).promos.get(0).promoPosition);
        assertEquals("MEMBER", stores.get(0).promos.get(1).promoPosition);
    }

    @Test
    public void validateSales201ParsesStagingShape() {
        String raw = "{\"store_code\":\"SNE\",\"status\":\"for_matching\","
                + "\"portal_gross_amount\":1999.00,\"portal_qty\":1,"
                + "\"for_matching_at\":\"2026-11-29T20:05:00+08:00\","
                + "\"promos\":[{\"promo_code\":\"188660\",\"items\":[{"
                + "\"item_id\":\"1826920\",\"barcode_no\":\"0000001826920\",\"stock_no\":\"C-83-264AM\","
                + "\"item_desc\":\"C-83-264AM - BR-LV/MED\",\"manual_price\":1999.00,\"qty\":1,"
                + "\"disc_pct\":0,\"customer_info\":null,\"system_price\":1999.00}]}],"
                + "\"same_store_code\":null,\"same_store_amount\":null,\"same_store_qty\":null}";
        ValidateSalesResponse body = ApiClient.gson().fromJson(raw, ValidateSalesResponse.class);
        assertEquals("SNE", body.storeCode);
        assertEquals("for_matching", body.status);
        assertEquals(0, body.portalGrossAmount.compareTo(new BigDecimal("1999.00")));
        assertEquals(Integer.valueOf(1), body.portalQty);
        assertNotNull(body.promos);
        assertEquals(1, body.promos.size());
        assertEquals("188660", body.promos.get(0).promoCode);
        assertEquals(0.0, body.promos.get(0).items.get(0).discPct, 0.001);
        assertTrue(body.promos.get(0).items.get(0).systemPrice.compareTo(BigDecimal.ZERO) > 0);
    }

    @Test
    public void discPctAcceptsStringInValidateResponse() {
        String raw = "{\"store_code\":\"SNE\",\"status\":\"for_matching\",\"promos\":["
                + "{\"promo_code\":\"188660\",\"items\":[{\"barcode_no\":\"1\",\"disc_pct\":\"10\"}]}]}";
        ValidateSalesResponse body = ApiClient.gson().fromJson(raw, ValidateSalesResponse.class);
        assertEquals(10.0, body.promos.get(0).items.get(0).discPct, 0.001);
    }
}
