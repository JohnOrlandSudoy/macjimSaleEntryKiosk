package com.macjim.saleskiosk.data.api;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.macjim.saleskiosk.BuildConfig;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public final class ApiClient {

    private static final String FALLBACK = "https://kiosk.invalid/api/kiosk/v1/";

    private ApiClient() {
    }

    public static Gson gson() {
        return new GsonBuilder().serializeNulls().create();
    }

    public static KioskApi create(Context context, DeviceTokenStore tokens, HeadersInterceptor.DeviceIdSource deviceIds,
                                  String baseUrl) {
        OkHttpClient.Builder http = new OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .addInterceptor(new HeadersInterceptor(deviceIds, BuildConfig.VERSION_NAME))
                .addInterceptor(new AuthInterceptor(tokens));
        HttpLogs.add(http);
        FlavorInterceptors.add(http, context);
        return new Retrofit.Builder()
                .baseUrl(normalize(baseUrl))
                .client(http.build())
                .addConverterFactory(GsonConverterFactory.create(gson()))
                .build()
                .create(KioskApi.class);
    }

    static String normalize(String raw) {
        if (raw == null) {
            return FALLBACK;
        }
        String trimmed = raw.trim();
        if (!trimmed.startsWith("https://")) {
            return FALLBACK;
        }
        return trimmed.endsWith("/") ? trimmed : trimmed + "/";
    }
}
