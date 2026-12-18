package com.macjim.saleskiosk.data.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.macjim.saleskiosk.data.api.dto.JoyErrorBody;

/** Parses Joy API error JSON into a single display message. Never throws. */
public final class JoyErrorParser {

    private JoyErrorParser() {
    }

    public static String message(String rawJson) {
        if (rawJson == null || rawJson.trim().isEmpty()) {
            return "";
        }
        try {
            JoyErrorBody body = ApiClient.gson().fromJson(rawJson, JoyErrorBody.class);
            return message(body);
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    public static String message(JoyErrorBody body) {
        if (body == null) {
            return "";
        }
        String fromMessage = formatMessageElement(body.message);
        if (!fromMessage.isEmpty()) {
            return fromMessage;
        }
        if (body.error != null && !body.error.trim().isEmpty()) {
            return body.error.trim();
        }
        return "";
    }

    private static String formatMessageElement(JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return "";
        }
        if (element.isJsonPrimitive()) {
            JsonPrimitive primitive = element.getAsJsonPrimitive();
            if (primitive.isString()) {
                String text = primitive.getAsString();
                return text == null ? "" : text.trim();
            }
            return primitive.toString();
        }
        if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            StringBuilder joined = new StringBuilder();
            for (JsonElement part : array) {
                String piece = formatMessageElement(part);
                if (piece.isEmpty()) {
                    continue;
                }
                if (joined.length() > 0) {
                    joined.append("; ");
                }
                joined.append(piece);
            }
            return joined.toString();
        }
        return "";
    }
}