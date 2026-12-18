package com.macjim.saleskiosk.data.api;

/** In-memory token store for JVM tests. */
final class MemoryTokenStore implements TokenStore {

    private String token = "";
    private long loginAt;

    @Override
    public synchronized String getToken() {
        return token;
    }

    @Override
    public synchronized void putToken(String token) {
        this.token = token == null ? "" : token;
    }

    @Override
    public synchronized long getLoginAt() {
        return loginAt;
    }

    @Override
    public synchronized void putLoginAt(long millis) {
        loginAt = millis;
    }

    @Override
    public synchronized void clear() {
        token = "";
        loginAt = 0L;
    }
}
