package com.macjim.saleskiosk.data.api;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.macjim.saleskiosk.BuildConfig;

import java.math.BigDecimal;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public final class ApiClient {

    private static final String FALLBACK = "https://kiosk.invalid/api/";

    private ApiClient() {
    }

    public static Gson gson() {
        return new GsonBuilder()
                .serializeNulls()
                .registerTypeAdapter(BigDecimal.class, new BigDecimalMoneyAdapter())
                .create();
    }

    public static DsrApi create(Context context, TokenStore tokens,
                                HeadersInterceptor.DeviceIdSource deviceIds, String baseUrl) {
        String normalized = normalize(baseUrl);
        HeadersInterceptor headers = new HeadersInterceptor(deviceIds, BuildConfig.VERSION_NAME);
        OkHttpClient loginClient = loginClient(context, headers);
        AuthInterceptor auth = new AuthInterceptor(tokens, normalized, credentials(), loginClient);

        OkHttpClient.Builder http = baseHttp();
        http.addInterceptor(headers);
        http.addInterceptor(auth);
        HttpLogs.add(http);
        FlavorInterceptors.add(http, context);
        return new Retrofit.Builder()
                .baseUrl(normalized)
                .client(http.build())
                .addConverterFactory(GsonConverterFactory.create(gson()))
                .build()
                .create(DsrApi.class);
    }

    /** For Settings › Test login. Uses the same mock/live interceptors as the main client. */
    public static AuthInterceptor authFor(Context context, TokenStore tokens, String baseUrl) {
        String normalized = normalize(baseUrl);
        HeadersInterceptor headers = new HeadersInterceptor(() -> "", BuildConfig.VERSION_NAME);
        return new AuthInterceptor(tokens, normalized, credentials(), loginClient(context, headers));
    }

    private static OkHttpClient loginClient(Context context, HeadersInterceptor headers) {
        OkHttpClient.Builder loginHttp = baseHttp();
        loginHttp.addInterceptor(headers);
        HttpLogs.add(loginHttp);
        FlavorInterceptors.add(loginHttp, context);
        return loginHttp.build();
    }

    private static AuthInterceptor.Credentials credentials() {
        return new AuthInterceptor.Credentials() {
            @Override
            public String username() {
                return BuildConfig.DSR_USERNAME == null ? "" : BuildConfig.DSR_USERNAME;
            }

            @Override
            public String password() {
                return BuildConfig.DSR_PASSWORD == null ? "" : BuildConfig.DSR_PASSWORD;
            }
        };
    }

    private static OkHttpClient.Builder baseHttp() {
        return new OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS);
    }

    public static String normalize(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            String fromBuild = BuildConfig.DSR_BASE_URL;
            if (fromBuild != null && !fromBuild.trim().isEmpty() && fromBuild.startsWith("https://")) {
                return fromBuild.endsWith("/") ? fromBuild.trim() : fromBuild.trim() + "/";
            }
            return FALLBACK;
        }
        String trimmed = raw.trim();
        if (!trimmed.startsWith("https://")) {
            return FALLBACK;
        }
        return trimmed.endsWith("/") ? trimmed : trimmed + "/";
    }
}
