package com.macjim.saleskiosk.data.api;

import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Serializes money as a JSON number with scale 2 (HALF_UP), never as float. */
public final class BigDecimalMoneyAdapter extends TypeAdapter<BigDecimal> {

    @Override
    public void write(JsonWriter out, BigDecimal value) throws IOException {
        if (value == null) {
            out.nullValue();
            return;
        }
        BigDecimal scaled = value.setScale(2, RoundingMode.HALF_UP);
        out.jsonValue(scaled.toPlainString());
    }

    @Override
    public BigDecimal read(JsonReader in) throws IOException {
        if (in.peek() == JsonToken.NULL) {
            in.nextNull();
            return null;
        }
        if (in.peek() == JsonToken.STRING) {
            String raw = in.nextString();
            if (raw == null || raw.trim().isEmpty()) {
                return null;
            }
            return new BigDecimal(raw.trim());
        }
        if (in.peek() == JsonToken.NUMBER) {
            return new BigDecimal(in.nextString());
        }
        in.skipValue();
        return null;
    }
}