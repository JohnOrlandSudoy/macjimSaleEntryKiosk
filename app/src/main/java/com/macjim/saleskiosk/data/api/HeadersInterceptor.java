package com.macjim.saleskiosk.data.api;

import java.io.IOException;

import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;

/** Adds the headers every DSR call sends. */
public final class HeadersInterceptor implements Interceptor {

    public interface DeviceIdSource {
        String deviceId();
    }

    private final DeviceIdSource deviceIds;
    private final String appVersion;

    public HeadersInterceptor(DeviceIdSource deviceIds, String appVersion) {
        this.deviceIds = deviceIds;
        this.appVersion = appVersion;
    }

    @Override
    public Response intercept(Chain chain) throws IOException {
        String deviceId = "";
        try {
            String loaded = deviceIds.deviceId();
            if (loaded != null) {
                deviceId = loaded;
            }
        } catch (RuntimeException ignored) {
            deviceId = "";
        }
        Request.Builder builder = chain.request().newBuilder()
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("X-Device-Id", deviceId)
                .header("X-App-Version", appVersion);
        String path = chain.request().url().encodedPath();
        if (path.contains("validate-sales")) {
            builder.header("X-Client-App", "barcode");
        }
        return chain.proceed(builder.build());
    }
}
