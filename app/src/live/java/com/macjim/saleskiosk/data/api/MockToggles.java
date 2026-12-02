package com.macjim.saleskiosk.data.api;

/** The live flavor has no simulated server. */
public final class MockToggles {

    private MockToggles() {
    }

    public static boolean available() {
        return false;
    }

    public static void offline(boolean on) {
    }

    public static void serverError(boolean on) {
    }

    public static void unauthorized(boolean on) {
    }

    public static void delay(boolean on) {
    }

    public static void reset() {
    }
}
