package com.macjim.saleskiosk.data.api;

/** Debug switches for the mock flavor. Settings › About is the only caller. */
public final class MockToggles {

    private MockToggles() {
    }

    public static boolean available() {
        return true;
    }

    public static void offline(boolean on) {
        MockApiInterceptor.simulateOffline(on);
    }

    public static void serverError(boolean on) {
        MockApiInterceptor.simulate500(on);
    }

    public static void unauthorized(boolean on) {
        MockApiInterceptor.simulate401(on);
    }

    public static void delay(boolean on) {
        MockApiInterceptor.setDelayMs(on ? 3000L : 0L);
    }

    public static void invalidBarcodePromo(boolean on) {
        MockApiInterceptor.simulateInvalid(on);
    }

    public static void alreadySubmitted(boolean on) {
        MockApiInterceptor.simulateAlreadySubmitted(on);
    }

    public static void finalizedDay(boolean on) {
        MockApiInterceptor.simulateFinalized(on);
    }

    public static void beingProcessed(boolean on) {
        MockApiInterceptor.simulateBeingProcessed(on);
    }

    public static void rateLimited(boolean on) {
        MockApiInterceptor.simulate429(on);
    }

    public static void reset() {
        MockApiInterceptor.reset();
    }
}