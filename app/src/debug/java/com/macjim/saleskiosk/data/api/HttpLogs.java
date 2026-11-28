package com.macjim.saleskiosk.data.api;

import okhttp3.OkHttpClient;
import okhttp3.logging.HttpLoggingInterceptor;

final class HttpLogs {

    private HttpLogs() {
    }

    static void add(OkHttpClient.Builder builder) {
        HttpLoggingInterceptor logging = new HttpLoggingInterceptor();
        logging.setLevel(HttpLoggingInterceptor.Level.BASIC);
        logging.redactHeader("Authorization");
        builder.addInterceptor(logging);
    }
}
