package com.macjim.saleskiosk.data.api;

import android.content.Context;

import okhttp3.OkHttpClient;

final class FlavorInterceptors {

    private FlavorInterceptors() {
    }

    static void add(OkHttpClient.Builder builder, Context context) {
        builder.addInterceptor(new MockApiInterceptor(context));
    }
}
