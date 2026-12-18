package com.macjim.saleskiosk.data.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

public class AuthInterceptorTest {

    private MockWebServer server;
    private MemoryTokenStore tokens;

    @Before
    public void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        tokens = new MemoryTokenStore();
    }

    @After
    public void tearDown() throws Exception {
        server.shutdown();
    }

    @Test
    public void loginSuccessStoresAccessToken() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(201)
                .setBody("{\"accessToken\":\"tok_abc\"}"));
        String token = interceptor(new OkHttpClient()).loginBlocking();
        assertEquals("tok_abc", token);
        assertEquals("tok_abc", tokens.getToken());
        assertTrue(tokens.getLoginAt() > 0L);
        RecordedRequest logged = server.takeRequest();
        assertEquals("/auth/login-user", logged.getPath());
        assertTrue(logged.getBody().readUtf8().contains("\"username\""));
    }

    @Test
    public void login401ReturnsNull() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(401)
                .setBody("{\"statusCode\":401,\"message\":\"Unauthorized\"}"));
        assertEquals(null, interceptor(new OkHttpClient()).loginBlocking());
        assertEquals("", tokens.getToken());
    }

    @Test
    public void validateSales401TriggersOneReloginAndOneRetry() throws Exception {
        tokens.putToken("stale");
        AtomicInteger protectedHits = new AtomicInteger();
        // First protected call → 401; login → 201; retry protected → 201
        server.enqueue(new MockResponse().setResponseCode(401).setBody("{\"message\":\"expired\"}"));
        server.enqueue(new MockResponse().setResponseCode(201).setBody("{\"accessToken\":\"fresh\"}"));
        server.enqueue(new MockResponse().setResponseCode(201)
                .setBody("{\"store_code\":\"SNE\",\"status\":\"for_matching\"}"));

        OkHttpClient loginClient = new OkHttpClient();
        AuthInterceptor auth = interceptor(loginClient);
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(auth).build();
        Request request = new Request.Builder()
                .url(server.url("/daily-sales-validator/validate-sales"))
                .post(okhttp3.RequestBody.create("{}", okhttp3.MediaType.parse("application/json")))
                .header("Idempotency-Key", "key-1")
                .build();
        try (Response response = client.newCall(request).execute()) {
            assertEquals(201, response.code());
            protectedHits.incrementAndGet();
        }
        assertEquals("fresh", tokens.getToken());
        assertEquals(3, server.getRequestCount());
        RecordedRequest first = server.takeRequest();
        assertEquals("/daily-sales-validator/validate-sales", first.getPath());
        assertEquals("Bearer stale", first.getHeader("Authorization"));
        RecordedRequest login = server.takeRequest();
        assertEquals("/auth/login-user", login.getPath());
        RecordedRequest retry = server.takeRequest();
        assertEquals("/daily-sales-validator/validate-sales", retry.getPath());
        assertEquals("Bearer fresh", retry.getHeader("Authorization"));
        assertEquals(1, protectedHits.get());
    }

    private AuthInterceptor interceptor(OkHttpClient loginClient) {
        return new AuthInterceptor(
                tokens,
                server.url("/").toString(),
                new AuthInterceptor.Credentials() {
                    @Override
                    public String username() {
                        return "user";
                    }

                    @Override
                    public String password() {
                        return "pass";
                    }
                },
                loginClient,
                () -> 1_700_000_000_000L);
    }
}
