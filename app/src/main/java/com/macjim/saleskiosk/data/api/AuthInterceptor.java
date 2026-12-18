package com.macjim.saleskiosk.data.api;

import com.macjim.saleskiosk.BuildConfig;
import com.macjim.saleskiosk.data.api.dto.LoginRequest;
import com.macjim.saleskiosk.data.api.dto.LoginResponse;

import java.io.IOException;

import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Attaches the Bearer access token and, on HTTP 401, logs in once then retries the
 * failed call once. Never logs credentials or the token.
 */
public final class AuthInterceptor implements Interceptor {

    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
    private static final Object LOGIN_LOCK = new Object();

    private final TokenStore tokens;
    private final String baseUrl;
    private final Credentials credentials;
    private final OkHttpClient loginClient;
    private final Clock clock;

    public interface Credentials {
        String username();

        String password();
    }

    public interface Clock {
        long nowMs();
    }

    public AuthInterceptor(TokenStore tokens, String baseUrl, Credentials credentials,
                           OkHttpClient loginClient) {
        this(tokens, baseUrl, credentials, loginClient, System::currentTimeMillis);
    }

    public AuthInterceptor(TokenStore tokens, String baseUrl, Credentials credentials,
                           OkHttpClient loginClient, Clock clock) {
        this.tokens = tokens;
        this.baseUrl = baseUrl;
        this.credentials = credentials;
        this.loginClient = loginClient;
        this.clock = clock;
    }

    @Override
    public Response intercept(Chain chain) throws IOException {
        Request original = chain.request();
        if (isLogin(original)) {
            return chain.proceed(original);
        }
        Request withAuth = withBearer(original, tokens.getToken());
        Response first = chain.proceed(withAuth);
        if (first.code() != 401) {
            return first;
        }
        first.close();
        String fresh;
        synchronized (LOGIN_LOCK) {
            fresh = loginBlocking();
        }
        if (fresh == null || fresh.isEmpty()) {
            return chain.proceed(withBearer(original, tokens.getToken()));
        }
        return chain.proceed(withBearer(original, fresh));
    }

    /** Performs login and stores the token. Null when login fails. Never logs secrets. */
    public String loginBlocking() throws IOException {
        String user = credentials.username();
        String pass = credentials.password();
        if ((user == null || user.isEmpty() || pass == null || pass.isEmpty())
                && !BuildConfig.USE_MOCK_API) {
            return null;
        }
        if (user == null || user.isEmpty()) {
            user = "mock";
        }
        if (pass == null || pass.isEmpty()) {
            pass = "mock";
        }
        LoginRequest body = new LoginRequest(user, pass);
        String json = ApiClient.gson().toJson(body);
        Request request = new Request.Builder()
                .url(baseUrl + "auth/login-user")
                .post(RequestBody.create(json, JSON))
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .build();
        try (Response response = loginClient.newCall(request).execute()) {
            ResponseBody responseBody = response.body();
            String raw = responseBody == null ? "" : responseBody.string();
            if (!response.isSuccessful() || raw.isEmpty()) {
                return null;
            }
            LoginResponse parsed = ApiClient.gson().fromJson(raw, LoginResponse.class);
            if (parsed == null || parsed.accessToken == null || parsed.accessToken.isEmpty()) {
                return null;
            }
            tokens.putToken(parsed.accessToken);
            tokens.putLoginAt(clock.nowMs());
            return parsed.accessToken;
        }
    }

    private static Request withBearer(Request request, String token) {
        if (token == null || token.isEmpty()) {
            return request;
        }
        return request.newBuilder().header("Authorization", "Bearer " + token).build();
    }

    private static boolean isLogin(Request request) {
        String path = request.url().encodedPath();
        return path.endsWith("/auth/login-user") || path.endsWith("auth/login-user");
    }
}
