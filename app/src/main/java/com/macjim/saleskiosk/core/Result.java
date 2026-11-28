package com.macjim.saleskiosk.core;

/** Repository outcome. A wrong PIN is {@code ok(false)}; {@code fail} is a storage or read error. */
public final class Result<T> {

    public final T value;
    public final String error;

    private Result(T value, String error) {
        this.value = value;
        this.error = error;
    }

    public static <T> Result<T> ok(T value) {
        return new Result<>(value, null);
    }

    public static <T> Result<T> fail(String error) {
        return new Result<>(null, error);
    }

    public boolean isOk() {
        return error == null;
    }
}
