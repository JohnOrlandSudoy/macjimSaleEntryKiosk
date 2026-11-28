package com.macjim.saleskiosk.data.api;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.macjim.saleskiosk.data.api.dto.ApiErrorResponse;
import com.macjim.saleskiosk.data.api.dto.BatchResponse;
import com.macjim.saleskiosk.data.api.dto.ClearResponse;
import com.macjim.saleskiosk.data.api.dto.DaysResponse;
import com.macjim.saleskiosk.data.api.dto.ItemDto;
import com.macjim.saleskiosk.data.api.dto.ItemsResponse;
import com.macjim.saleskiosk.data.api.dto.SalesBatchBody;
import com.macjim.saleskiosk.data.api.dto.StoreConfigResponse;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;

/**
 * Answers every kiosk endpoint from {@code assets/mock} and remembers batches in memory.
 * Settings toggles call the static methods. There is no Settings screen yet.
 */
public final class MockApiInterceptor implements Interceptor {

    public static final String ETAG = "\"17\"";

    private static final MediaType JSON = MediaType.parse("application/json");
    private static final List<MockApiInterceptor> ALL = new CopyOnWriteArrayList<>();
    private static volatile MockApiInterceptor current;

    private final Context context;
    private final Gson gson = ApiClient.gson();
    private final Map<String, StoredBatch> batches = new HashMap<>();
    private final Map<String, Integer> revisions = new HashMap<>();
    private final Set<String> locked = new HashSet<>();
    private final Map<String, ClearResponse> clears = new HashMap<>();
    private int batchSeq;
    private int clearSeq;
    private boolean simulateOffline;
    private boolean simulate500;
    private boolean simulate401;
    private long delayMs;
    private StoreConfigResponse config;
    private List<ItemDto> items;
    private String daysJson;
    private String historyJson;

    public MockApiInterceptor(Context context) {
        this.context = context.getApplicationContext();
        ALL.add(this);
        current = this;
    }

    /** The interceptor just installed. Tests keep this reference if another client is created later. */
    public static MockApiInterceptor newest() {
        return ALL.get(ALL.size() - 1);
    }

    public void setSimulate401(boolean on) {
        simulate401 = on;
    }

    public void resetState() {
        clearState();
    }

    public void approveRequest(String requestId) {
        markApproved(requestId);
    }

    public static void simulateOffline(boolean on) {
        if (current != null) {
            current.simulateOffline = on;
        }
    }

    public static void simulate500(boolean on) {
        if (current != null) {
            current.simulate500 = on;
        }
    }

    public static void simulate401(boolean on) {
        if (current != null) {
            current.simulate401 = on;
        }
    }

    public static void setDelayMs(long delayMs) {
        if (current != null) {
            current.delayMs = delayMs;
        }
    }

    /** Clears batches, locks, and clear-requests. Used by tests and the later Reset toggle. */
    public static void reset() {
        if (current != null) {
            current.clearState();
        }
    }

    /** Test hook: the next status poll for this id returns APPROVED. */
    public static void approve(String requestId) {
        if (current != null) {
            current.markApproved(requestId);
        }
    }

    @Override
    public Response intercept(Chain chain) throws IOException {
        if (delayMs > 0) {
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        if (simulateOffline) {
            throw new IOException("simulated offline");
        }
        Request request = chain.request();
        if (simulate500) {
            return json(request, 500, error("INTERNAL", "Simulated server error"));
        }
        String route = route(request.url().encodedPath());
        if (simulate401 && !route.equals("health") && !route.equals("devices/register")) {
            return json(request, 401, error("UNAUTHORIZED", "Simulated unauthorised"));
        }
        synchronized (this) {
            return dispatch(request, route);
        }
    }

    private Response dispatch(Request request, String route) throws IOException {
        if (route.equals("health") && request.method().equals("GET")) {
            return json(request, 200, "{\"status\":\"ok\",\"api_version\":\"1.0\",\"server_time\":\"2026-11-25T18:40:00+08:00\"}");
        }
        if (route.equals("devices/register") && request.method().equals("POST")) {
            return register(request);
        }
        if (route.equals("devices/token/rotate") && request.method().equals("POST")) {
            return json(request, 200, "{\"device_token\":\"kdt_mock_rotated\",\"token_expires_at\":\"2027-05-25T00:00:00+08:00\",\"device_id\":\"mock\",\"store_code\":\"SJDM\"}");
        }
        if (route.equals("items/lookup") && request.method().equals("GET")) {
            return lookup(request);
        }
        if (route.equals("items") && request.method().equals("GET")) {
            return items(request);
        }
        if (route.equals("sales-batches") && request.method().equals("POST")) {
            return postBatch(request);
        }
        if (route.startsWith("sales-batches/") && request.method().equals("GET")) {
            return getBatch(request, route.substring("sales-batches/".length()));
        }
        if (route.startsWith("clear-requests/") && request.method().equals("GET")) {
            return clearStatus(request, route.substring("clear-requests/".length()));
        }
        String[] parts = route.split("/");
        if (parts.length >= 3 && parts[0].equals("stores")) {
            String store = parts[1];
            if (parts.length == 3 && parts[2].equals("config") && request.method().equals("GET")) {
                return config(request);
            }
            if (parts.length == 3 && parts[2].equals("days") && request.method().equals("GET")) {
                return days(request);
            }
            if (parts.length == 4 && parts[2].equals("days") && request.method().equals("GET")) {
                return oneDay(request, parts[3]);
            }
            if (parts.length == 3 && parts[2].equals("history") && request.method().equals("GET")) {
                return json(request, 200, history());
            }
            if (parts.length == 5 && parts[2].equals("weeks") && parts[4].equals("clear-requests") && request.method().equals("POST")) {
                return clearWeek(request, store, parts[3]);
            }
        }
        return json(request, 404, error("NOT_FOUND", "No mock route"));
    }

    private Response config(Request request) throws IOException {
        if (ETAG.equals(request.header("If-None-Match"))) {
            return new Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(304)
                    .message("Not Modified")
                    .header("ETag", ETAG)
                    .body(ResponseBody.create(new byte[0], JSON))
                    .build();
        }
        return json(request, 200, read("mock/config.json")).newBuilder().header("ETag", ETAG).build();
    }

    private Response items(Request request) throws IOException {
        int limit = 50;
        String limitRaw = request.url().queryParameter("limit");
        if (limitRaw != null) {
            try {
                limit = Integer.parseInt(limitRaw);
            } catch (NumberFormatException ignored) {
                limit = 50;
            }
        }
        if (limit < 1) {
            limit = 50;
        }
        int start = 0;
        String cursor = request.url().queryParameter("cursor");
        if (cursor != null && !cursor.isEmpty()) {
            try {
                start = Integer.parseInt(cursor);
            } catch (NumberFormatException e) {
                return json(request, 400, error("BAD_REQUEST", "Bad cursor"));
            }
        }
        List<ItemDto> all = items();
        if (start < 0 || start > all.size()) {
            start = all.size();
        }
        int end = Math.min(start + limit, all.size());
        ItemsResponse page = new ItemsResponse();
        page.items = new ArrayList<>(all.subList(start, end));
        page.nextCursor = end < all.size() ? Integer.toString(end) : null;
        page.serverTime = "2026-11-25T18:40:00+08:00";
        return json(request, 200, gson.toJson(page));
    }

    private Response lookup(Request request) throws IOException {
        String barcode = request.url().queryParameter("barcode");
        for (ItemDto item : items()) {
            if (item.barcode.equals(barcode)) {
                return json(request, 200, gson.toJson(item));
            }
        }
        return json(request, 404, error("NOT_FOUND", "Barcode not in item master"));
    }

    private Response days(Request request) throws IOException {
        DaysResponse fixture = gson.fromJson(days(), DaysResponse.class);
        String from = request.url().queryParameter("from");
        String to = request.url().queryParameter("to");
        DaysResponse filtered = new DaysResponse();
        filtered.storeCode = fixture.storeCode;
        filtered.serverTime = fixture.serverTime;
        filtered.days = new ArrayList<>();
        if (fixture.days != null) {
            for (com.macjim.saleskiosk.data.api.dto.DayDto day : fixture.days) {
                if (from != null && day.businessDate.compareTo(from) < 0) {
                    continue;
                }
                if (to != null && day.businessDate.compareTo(to) > 0) {
                    continue;
                }
                filtered.days.add(day);
            }
        }
        return json(request, 200, gson.toJson(filtered));
    }

    private Response oneDay(Request request, String date) throws IOException {
        DaysResponse fixture = gson.fromJson(days(), DaysResponse.class);
        if (fixture.days != null) {
            for (com.macjim.saleskiosk.data.api.dto.DayDto day : fixture.days) {
                if (date.equals(day.businessDate)) {
                    return json(request, 200, gson.toJson(day));
                }
            }
        }
        return json(request, 404, error("NOT_FOUND", "Day not found"));
    }

    private Response postBatch(Request request) throws IOException {
        String raw = body(request);
        String key = request.header("Idempotency-Key");
        if (key == null || key.isEmpty()) {
            return json(request, 400, error("BAD_REQUEST", "Missing Idempotency-Key"));
        }
        String hash = sha256(raw);
        StoredBatch previous = batches.get(key);
        if (previous != null) {
            if (!previous.hash.equals(hash)) {
                return json(request, 409, error("IDEMPOTENCY_KEY_MISMATCH", "Key was used with a different body"));
            }
            if (previous.code == 201) {
                ApiErrorResponse duplicate = new ApiErrorResponse();
                duplicate.error = new ApiErrorResponse.Error();
                duplicate.error.code = "DUPLICATE_SUBMISSION";
                duplicate.error.message = "Already processed";
                duplicate.error.requestId = "req_mock";
                duplicate.originalResult = gson.fromJson(previous.body, BatchResponse.class);
                return json(request, 409, gson.toJson(duplicate));
            }
            return json(request, previous.code, previous.body);
        }
        SalesBatchBody batch = gson.fromJson(raw, SalesBatchBody.class);
        MockBatchChecker checked = MockBatchChecker.check(gson, batch, config(), locked);
        if (checked.code != 0) {
            batches.put(key, new StoredBatch(hash, checked.code, checked.body));
            return json(request, checked.code, checked.body);
        }
        batchSeq++;
        String dateKey = batch.storeCode + "|" + batch.businessDate;
        int revision = revisions.getOrDefault(dateKey, 0) + 1;
        revisions.put(dateKey, revision);
        BatchResponse created = new BatchResponse();
        created.batchId = "bat_" + batch.businessDate.replace("-", "") + "_" + batch.storeCode + "_" + batchSeq;
        created.revision = revision;
        created.status = "SENT";
        created.approvalStatus = "PENDING_APPROVAL";
        created.storeCode = batch.storeCode;
        created.businessDate = batch.businessDate;
        created.receivedAt = "2026-11-25T20:05:11+08:00";
        created.serverTotals = new BatchResponse.Totals();
        created.serverTotals.qtyTotal = batch.batchTotals.qtyTotal;
        created.serverTotals.netTotal = batch.batchTotals.netTotal;
        created.serverTotals.cash = batch.batchTotals.cash;
        created.serverTotals.card = batch.batchTotals.card;
        created.promos = new ArrayList<>();
        created.warnings = new ArrayList<>();
        for (SalesBatchBody.Promo promo : batch.promos) {
            locked.add(batch.storeCode + "|" + batch.businessDate + "|" + promo.promoCode);
            BatchResponse.Promo row = new BatchResponse.Promo();
            row.promoCode = promo.promoCode;
            row.status = "SENT";
            row.locked = true;
            row.serverNetTotal = promo.netTotal;
            row.serverQty = promo.qtyTotal;
            row.dayOff = promo.dayOff;
            created.promos.add(row);
        }
        String body = gson.toJson(created);
        batches.put(key, new StoredBatch(hash, 201, body));
        return json(request, 201, body);
    }

    private Response getBatch(Request request, String id) {
        for (StoredBatch stored : batches.values()) {
            if (stored.code == 201 && stored.body.contains("\"batch_id\":\"" + id + "\"")) {
                return json(request, 200, stored.body);
            }
        }
        return json(request, 404, error("NOT_FOUND", "Batch not found"));
    }

    private Response clearWeek(Request request, String store, String weekKey) throws IOException {
        JsonObject raw = JsonParser.parseString(body(request)).getAsJsonObject();
        boolean verified = raw.has("master_pin_verified") && raw.get("master_pin_verified").getAsBoolean();
        if (!verified) {
            return json(request, 422, error("CLEAR_NOT_ALLOWED", "Master PIN was not verified"));
        }
        clearSeq++;
        ClearResponse response = new ClearResponse();
        response.requestId = "clr_" + clearSeq;
        response.status = "PENDING_APPROVAL";
        response.weekKey = weekKey;
        clears.put(response.requestId, response);
        return json(request, 202, gson.toJson(response));
    }

    private Response clearStatus(Request request, String id) {
        ClearResponse stored = clears.get(id);
        if (stored == null) {
            return json(request, 404, error("NOT_FOUND", "Clear request not found"));
        }
        return json(request, 200, gson.toJson(stored));
    }

    private Response register(Request request) throws IOException {
        JsonObject raw = JsonParser.parseString(body(request)).getAsJsonObject();
        String code = raw.has("pairing_code") ? raw.get("pairing_code").getAsString() : "";
        if (code.length() != 6) {
            return json(request, 400, error("PAIRING_CODE_INVALID", "Pairing code must be 6 digits"));
        }
        String device = raw.has("device_id") ? raw.get("device_id").getAsString() : "";
        String store = raw.has("store_code") ? raw.get("store_code").getAsString() : "SJDM";
        return json(request, 200, "{\"device_token\":\"kdt_mock_sjdm\",\"token_expires_at\":\"2027-05-25T00:00:00+08:00\",\"device_id\":"
                + gson.toJson(device) + ",\"store_code\":" + gson.toJson(store) + "}");
    }

    private void markApproved(String requestId) {
        synchronized (this) {
            ClearResponse stored = clears.get(requestId);
            if (stored != null) {
                stored.status = "APPROVED";
            }
        }
    }

    private void clearState() {
        synchronized (this) {
            batches.clear();
            revisions.clear();
            locked.clear();
            clears.clear();
            simulateOffline = false;
            simulate500 = false;
            simulate401 = false;
            delayMs = 0;
        }
    }

    private StoreConfigResponse config() throws IOException {
        if (config == null) {
            config = gson.fromJson(read("mock/config.json"), StoreConfigResponse.class);
        }
        return config;
    }

    private List<ItemDto> items() throws IOException {
        if (items == null) {
            items = new ArrayList<>();
            addItems(items, "mock/items_page1.json");
            addItems(items, "mock/items_page2.json");
        }
        return items;
    }

    private void addItems(List<ItemDto> into, String asset) throws IOException {
        ItemsResponse page = gson.fromJson(read(asset), ItemsResponse.class);
        if (page.items != null) {
            into.addAll(page.items);
        }
    }

    private String days() throws IOException {
        if (daysJson == null) {
            daysJson = read("mock/days.json");
        }
        return daysJson;
    }

    private String history() throws IOException {
        if (historyJson == null) {
            historyJson = read("mock/history.json");
        }
        return historyJson;
    }

    private String read(String asset) throws IOException {
        try (InputStream in = context.getAssets().open(asset)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int n;
            while ((n = in.read(buffer)) >= 0) {
                out.write(buffer, 0, n);
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static String body(Request request) throws IOException {
        Buffer buffer = new Buffer();
        if (request.body() != null) {
            request.body().writeTo(buffer);
        }
        return buffer.readUtf8();
    }

    private static String sha256(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte value : digest) {
                hex.append(String.format(Locale.US, "%02x", value));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String error(String code, String message) {
        return MockBatchChecker.error(gson, 0, code, message, null, null).body;
    }

    private Response json(Request request, int code, String body) {
        return new Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(httpMessage(code))
                .body(ResponseBody.create(body == null ? "" : body, JSON))
                .build();
    }

    private static String route(String path) {
        int marker = path.indexOf("/v1/");
        String rest = marker >= 0 ? path.substring(marker + 4) : path;
        if (rest.startsWith("/")) {
            rest = rest.substring(1);
        }
        if (rest.endsWith("/")) {
            rest = rest.substring(0, rest.length() - 1);
        }
        return rest;
    }

    private static String httpMessage(int code) {
        if (code == 200) {
            return "OK";
        }
        if (code == 201) {
            return "Created";
        }
        if (code == 202) {
            return "Accepted";
        }
        if (code == 400) {
            return "Bad Request";
        }
        if (code == 401) {
            return "Unauthorized";
        }
        if (code == 404) {
            return "Not Found";
        }
        if (code == 409) {
            return "Conflict";
        }
        if (code == 422) {
            return "Unprocessable Entity";
        }
        return "Error";
    }

    private static final class StoredBatch {
        final String hash;
        final int code;
        final String body;

        StoredBatch(String hash, int code, String body) {
            this.hash = hash;
            this.code = code;
            this.body = body;
        }
    }
}
