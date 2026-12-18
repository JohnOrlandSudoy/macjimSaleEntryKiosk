package com.macjim.saleskiosk.data.api;

/** Access-token cache. Implementations must never log the token. */
public interface TokenStore {

    String getToken();

    void putToken(String token);

    long getLoginAt();

    void putLoginAt(long millis);

    void clear();
}
