package com.macjim.saleskiosk.data.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class JoyErrorParserTest {

    @Test
    public void parsesStatusCodeTimestampPathMessage() {
        String raw = "{\"statusCode\":409,\"timestamp\":\"2026-11-28T10:00:00.000Z\","
                + "\"path\":\"/api/daily-sales-validator/validate-sales\","
                + "\"message\":\"Sales already exist. You can only submit once.\"}";
        assertEquals("Sales already exist. You can only submit once.", JoyErrorParser.message(raw));
    }

    @Test
    public void toleratesErrorFieldAndMessageArray() {
        assertEquals("Unauthorized", JoyErrorParser.message(
                "{\"statusCode\":401,\"message\":null,\"error\":\"Unauthorized\"}"));
        assertEquals("bad barcode; bad promo", JoyErrorParser.message(
                "{\"statusCode\":400,\"message\":[\"bad barcode\",\"bad promo\"]}"));
        assertTrue(JoyErrorParser.message("").isEmpty());
        assertTrue(JoyErrorParser.message("not-json").isEmpty());
    }
}
