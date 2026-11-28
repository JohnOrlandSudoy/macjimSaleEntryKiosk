package com.macjim.saleskiosk.data.api;

import java.io.IOException;

import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;

/** Bearer token on every call except health and device registration. */
public final class AuthInterceptor implements Interceptor {

    private final DeviceTokenStore tokens;

    public AuthInterceptor(DeviceTokenStore tokens) {
        this.tokens = tokens;
    }

    @Override
    public Response intercept(Chain chain) throws IOException {
        Request request = chain.request();
        String path = request.url().encodedPath();
        if (path.endsWith("/health") || path.endsWith("/devices/register")) {
            return chain.proceed(request);
        }
        String token = tokens.get();
        if (token != null && !token.isEmpty()) {
            request = request.newBuilder().header("Authorization", "Bearer " + token).build();
        }
        return chain.proceed(request);
    }
}
