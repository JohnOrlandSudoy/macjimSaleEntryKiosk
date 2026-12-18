package com.macjim.saleskiosk.data.api;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.macjim.saleskiosk.data.api.dto.DayStatusDto;
import com.macjim.saleskiosk.data.api.dto.PromoListStoreDto;
import com.macjim.saleskiosk.data.api.dto.ValidateSalesItemRequest;
import com.macjim.saleskiosk.data.api.dto.ValidateSalesRequest;
import com.macjim.saleskiosk.data.api.dto.ValidateSalesResponse;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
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
 * Answers Joy's five DSR endpoints from {@code assets/mock} and keeps validate-sales state in memory.
 * Settings toggles and query {@code ?mock=} hooks call the static methods.
 */
public final class MockApiInterceptor implements Interceptor {

    private static final MediaType JSON = MediaType.parse("application/json");
    private static final Set<String> FIXTURE_STORES = new HashSet<>();
    private static final Type PROMO_LIST_TYPE = new TypeToken<List<PromoListStoreDto>>() {
    }.getType();
    private static final Type DAY_STATUSES_TYPE = new TypeToken<List<DayStatusDto>>() {
    }.getType();

    static {
        FIXTURE_STORES.add("SNE");
        FIXTURE_STORES.add("SJDM");
    }

    /** Fixed date that always returns 409 finalized (staging Nov 28). */
    private static final String DATE_FINALIZED = "2026-11-28";

    private static final List<MockApiInterceptor> ALL = new CopyOnWriteArrayList<>();
    private static volatile MockApiInterceptor current;

    private final Context context;
    private final Gson gson = ApiClient.gson();

    private final Map<String, StoredIdempotency> idempotency = new HashMap<>();
    private final Set<String> submittedDays = new HashSet<>();
    private final Set<String> knownPromoCodes = new HashSet<>();
    private final Map<String, CatalogItem> catalog = new HashMap<>();

    private boolean simulateOffline;
    private boolean simulate500;
    private boolean simulate401;
    private boolean simulateInvalid;
    private boolean simulateAlreadySubmitted;
    private boolean simulateFinalized;
    private boolean simulateBeingProcessed;
    private boolean simulate429;
    private long delayMs;

    private String promoListJson;
    private String dayStatusesJson;
    private String storePromoSalesJson;

    public MockApiInterceptor(Context context) {
        this.context = context.getApplicationContext();
        ALL.add(this);
        current = this;
    }

    public static MockApiInterceptor newest() {
        return ALL.get(ALL.size() - 1);
    }

    public void setSimulate401(boolean on) {
        simulate401 = on;
    }

    public void resetState() {
        clearState();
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

    public static void simulateInvalid(boolean on) {
        if (current != null) {
            current.simulateInvalid = on;
        }
    }

    public static void simulateAlreadySubmitted(boolean on) {
        if (current != null) {
            current.simulateAlreadySubmitted = on;
        }
    }

    public static void simulateFinalized(boolean on) {
        if (current != null) {
            current.simulateFinalized = on;
        }
    }

    public static void simulateBeingProcessed(boolean on) {
        if (current != null) {
            current.simulateBeingProcessed = on;
        }
    }

    public static void simulate429(boolean on) {
        if (current != null) {
            current.simulate429 = on;
        }
    }

    public static void setDelayMs(long delayMs) {
        if (current != null) {
            current.delayMs = delayMs;
        }
    }

    public static void reset() {
        if (current != null) {
            current.clearState();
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
        String mockQuery = request.url().queryParameter("mock");
        if (mockQuery != null) {
            applyMockQuery(mockQuery);
        }
        if (simulate500 || "500".equals(mockQuery)) {
            return joy(request, 500, "Simulated server error");
        }
        if (simulate429 || "429".equals(mockQuery)) {
            return json(request, 429, joyErrorBody(request, 429, "Too many requests"))
                    .newBuilder()
                    .header("Retry-After", "30")
                    .build();
        }
        String route = route(request.url().encodedPath());
        if (simulate401 && !route.equals("auth/login-user")) {
            return joy(request, 401, "Simulated unauthorised");
        }
        synchronized (this) {
            return dispatch(request, route, mockQuery);
        }
    }

    private void applyMockQuery(String mockQuery) {
        simulateInvalid = "invalid".equals(mockQuery) || "400".equals(mockQuery);
        simulateAlreadySubmitted = "409-once".equals(mockQuery) || "already".equals(mockQuery);
        simulateFinalized = "409-finalized".equals(mockQuery) || "finalized".equals(mockQuery);
        simulateBeingProcessed = "409-processing".equals(mockQuery) || "processing".equals(mockQuery);
        simulate429 = "429".equals(mockQuery);
        simulate500 = "500".equals(mockQuery);
    }

    private Response dispatch(Request request, String route, String mockQuery) throws IOException {
        if (route.equals("auth/login-user") && request.method().equals("POST")) {
            return login(request);
        }
        if (route.equals("daily-sales-validator/promo-list") && request.method().equals("GET")) {
            return promoList(request);
        }
        if (route.equals("daily-sales-validator/validate-sales") && request.method().equals("POST")) {
            return validateSales(request, mockQuery);
        }
        if (route.equals("daily-sales-validator/day-statuses") && request.method().equals("GET")) {
            return dayStatuses(request);
        }
        if (route.equals("daily-sales-validator/store-promo-sales") && request.method().equals("GET")) {
            return storePromoSales(request);
        }
        return joy(request, 404, "No mock route: " + route);
    }

    private Response login(Request request) throws IOException {
        JsonObject raw = JsonParser.parseString(body(request)).getAsJsonObject();
        String username = text(raw, "username");
        String password = text(raw, "password");
        if (username.isEmpty() || password.isEmpty()) {
            return joy(request, 401, "Invalid username or password");
        }
        return json(request, 201, "{\"accessToken\":\"kdt_mock_access\"}");
    }

    private Response promoList(Request request) throws IOException {
        Response auth = requireBearer(request);
        if (auth != null) {
            return auth;
        }
        String store = request.url().queryParameter("store_code");
        if (store != null && !store.isEmpty() && !FIXTURE_STORES.contains(store)) {
            return json(request, 200, "[]");
        }
        List<PromoListStoreDto> rows = gson.fromJson(promoListFixture(), PROMO_LIST_TYPE);
        if (store != null && FIXTURE_STORES.contains(store) && rows != null && !rows.isEmpty()) {
            rows.get(0).promoAssigned = store;
        }
        return json(request, 200, gson.toJson(rows));
    }

    private Response dayStatuses(Request request) throws IOException {
        Response auth = requireBearer(request);
        if (auth != null) {
            return auth;
        }
        String store = request.url().queryParameter("store_code");
        if (store != null && !store.isEmpty() && !FIXTURE_STORES.contains(store)) {
            return json(request, 200, "[]");
        }
        List<DayStatusDto> all = gson.fromJson(dayStatusesFixture(), DAY_STATUSES_TYPE);
        String from = request.url().queryParameter("from");
        String to = request.url().queryParameter("to");
        List<DayStatusDto> filtered = new ArrayList<>();
        if (all != null) {
            for (DayStatusDto row : all) {
                if (from != null && row.date.compareTo(from) < 0) {
                    continue;
                }
                if (to != null && row.date.compareTo(to) > 0) {
                    continue;
                }
                filtered.add(row);
            }
        }
        return json(request, 200, gson.toJson(filtered));
    }

    private Response storePromoSales(Request request) throws IOException {
        Response auth = requireBearer(request);
        if (auth != null) {
            return auth;
        }
        String store = request.url().queryParameter("store_code");
        if (store != null && !store.isEmpty() && !FIXTURE_STORES.contains(store)) {
            return json(request, 200, "{\"store_code\":" + gson.toJson(store) + ",\"dates\":[]}");
        }
        String fixture = storePromoSalesFixture();
        if (store != null && FIXTURE_STORES.contains(store)) {
            JsonObject root = JsonParser.parseString(fixture).getAsJsonObject();
            root.addProperty("store_code", store);
            fixture = gson.toJson(root);
        }
        return json(request, 200, fixture);
    }

    private Response validateSales(Request request, String mockQuery) throws IOException {
        Response auth = requireBearer(request);
        if (auth != null) {
            return auth;
        }
        String contentType = request.header("Content-Type");
        if (contentType == null || !contentType.toLowerCase(Locale.US).contains("application/json")) {
            return joy(request, 400, "Content-Type must be application/json");
        }
        String clientApp = request.header("X-Client-App");
        if (!"barcode".equals(clientApp)) {
            return joy(request, 400, "X-Client-App must be barcode");
        }
        String key = request.header("Idempotency-Key");
        if (key == null || key.isEmpty()) {
            return joy(request, 400, "Missing Idempotency-Key");
        }

        String raw = body(request);
        String hash = sha256(raw);
        StoredIdempotency previous = idempotency.get(key);
        if (previous != null) {
            if (!previous.hash.equals(hash)) {
                return joy(request, 409, "Idempotency-Key was already used with a different request body");
            }
            return json(request, previous.httpCode, previous.body);
        }

        if (simulateBeingProcessed || "409-processing".equals(mockQuery)) {
            return storeIdempotency(request, key, hash, 409,
                    joyErrorBody(request, 409, "Submission for this date is being processed. Try again later."));
        }
        if (simulateFinalized || "409-finalized".equals(mockQuery)) {
            return storeIdempotency(request, key, hash, 409,
                    joyErrorBody(request, 409, "This date is finalized. Changes are made in the portal."));
        }

        ValidateSalesRequest payload = gson.fromJson(raw, ValidateSalesRequest.class);
        if (payload == null || payload.salesDate == null || payload.storeCode == null || payload.items == null) {
            return joy(request, 400, "Invalid request body");
        }
        if (DATE_FINALIZED.equals(payload.salesDate)) {
            return storeIdempotency(request, key, hash, 409,
                    joyErrorBody(request, 409, "This date is finalized. Changes are made in the portal."));
        }

        String dayKey = payload.storeCode + "|" + payload.salesDate;
        if (simulateAlreadySubmitted || submittedDays.contains(dayKey)) {
            return storeIdempotency(request, key, hash, 409,
                    joyErrorBody(request, 409,
                            "Sales for this store and date already exist. You may only submit once."));
        }

        ensurePromoCodes();
        ensureCatalog();
        if (simulateInvalid) {
            return storeIdempotency(request, key, hash, 400,
                    joyErrorBody(request, 400, "Invalid barcode or promo code"));
        }
        String validationError = validateItems(payload);
        if (validationError != null) {
            return storeIdempotency(request, key, hash, 400, joyErrorBody(request, 400, validationError));
        }

        String success = buildValidateSalesResponse(payload);
        submittedDays.add(dayKey);
        idempotency.put(key, new StoredIdempotency(hash, 201, success));
        return json(request, 201, success);
    }

    private Response storeIdempotency(Request request, String key, String hash, int code, String body) {
        idempotency.put(key, new StoredIdempotency(hash, code, body));
        return json(request, code, body);
    }

    private String validateItems(ValidateSalesRequest payload) {
        for (ValidateSalesItemRequest item : payload.items) {
            if (item == null) {
                return "Invalid item";
            }
            if (isTriggered(item.barcodeNo, "MOCK_INVALID", "INVALID_BARCODE")
                    || isTriggered(item.promoCode, "MOCK_INVALID_PROMO", "INVALID_PROMO")) {
                return "Invalid barcode or promo code";
            }
            if (item.promoCode == null || item.promoCode.isEmpty() || !knownPromoCodes.contains(item.promoCode)) {
                return "Invalid barcode or promo code";
            }
            if (item.barcodeNo == null || item.barcodeNo.isEmpty()) {
                return "Invalid barcode or promo code";
            }
            if (!catalog.containsKey(item.barcodeNo)) {
                return "Invalid barcode or promo code";
            }
            if (item.manualPrice == null || item.manualPrice.signum() <= 0) {
                return "manual_price must be greater than zero";
            }
            if (item.qty < 1) {
                return "qty must be at least 1";
            }
        }
        return null;
    }

    private static boolean isTriggered(String value, String... tokens) {
        if (value == null) {
            return false;
        }
        for (String token : tokens) {
            if (token.equalsIgnoreCase(value)) {
                return true;
            }
        }
        return false;
    }

    private String buildValidateSalesResponse(ValidateSalesRequest payload) throws IOException {
        Map<String, List<ValidateSalesResponse.ValidateSalesItemResponse>> byPromo = new LinkedHashMap<>();
        BigDecimal gross = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        int qtyTotal = 0;
        for (ValidateSalesItemRequest item : payload.items) {
            CatalogItem cat = catalog.get(item.barcodeNo);
            ValidateSalesResponse.ValidateSalesItemResponse row =
                    new ValidateSalesResponse.ValidateSalesItemResponse();
            row.itemId = cat.itemId;
            row.barcodeNo = item.barcodeNo;
            row.stockNo = cat.stockNo;
            row.itemDesc = cat.itemDesc;
            row.manualPrice = item.manualPrice.setScale(2, RoundingMode.HALF_UP);
            row.qty = item.qty;
            row.discPct = item.discPct == null ? 0.0 : item.discPct.doubleValue();
            row.customerInfo = item.customerInfo == null ? "" : item.customerInfo;
            row.systemPrice = cat.systemPrice;
            byPromo.computeIfAbsent(item.promoCode, ignored -> new ArrayList<>()).add(row);
            BigDecimal lineGross = row.manualPrice.multiply(BigDecimal.valueOf(item.qty))
                    .setScale(2, RoundingMode.HALF_UP);
            gross = gross.add(lineGross);
            qtyTotal += item.qty;
        }
        ValidateSalesResponse response = new ValidateSalesResponse();
        response.storeCode = payload.storeCode;
        response.status = "for_matching";
        response.portalGrossAmount = gross;
        response.portalQty = qtyTotal;
        response.forMatchingAt = "2026-11-29T14:32:11+08:00";
        response.sameStoreCode = payload.storeCode;
        response.sameStoreAmount = gross;
        response.sameStoreQty = qtyTotal;
        response.promos = new ArrayList<>();
        for (Map.Entry<String, List<ValidateSalesResponse.ValidateSalesItemResponse>> entry : byPromo.entrySet()) {
            ValidateSalesResponse.ValidateSalesPromoResponse promo =
                    new ValidateSalesResponse.ValidateSalesPromoResponse();
            promo.promoCode = entry.getKey();
            promo.items = entry.getValue();
            response.promos.add(promo);
        }
        return gson.toJson(response);
    }

    private Response requireBearer(Request request) {
        String auth = request.header("Authorization");
        if (auth == null || !auth.regionMatches(true, 0, "Bearer ", 0, 7)
                || auth.length() <= 7 || auth.substring(7).trim().isEmpty()) {
            return joy(request, 401, "Missing or invalid Authorization header");
        }
        return null;
    }

    private void ensurePromoCodes() throws IOException {
        if (!knownPromoCodes.isEmpty()) {
            return;
        }
        List<PromoListStoreDto> rows = gson.fromJson(promoListFixture(), PROMO_LIST_TYPE);
        if (rows != null) {
            for (PromoListStoreDto store : rows) {
                if (store.promos != null) {
                    for (com.macjim.saleskiosk.data.api.dto.PromoListItemDto promo : store.promos) {
                        knownPromoCodes.add(promo.promoCode);
                    }
                }
            }
        }
    }

    private void ensureCatalog() throws IOException {
        if (!catalog.isEmpty()) {
            return;
        }
        JsonObject root = JsonParser.parseString(read("mock/item_catalog.json")).getAsJsonObject();
        for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
            JsonObject row = entry.getValue().getAsJsonObject();
            CatalogItem item = new CatalogItem();
            item.itemId = row.get("item_id").getAsString();
            item.stockNo = row.get("stock_no").getAsString();
            item.itemDesc = row.get("item_desc").getAsString();
            item.systemPrice = row.get("system_price").getAsBigDecimal();
            catalog.put(entry.getKey(), item);
        }
    }

    private String promoListFixture() throws IOException {
        if (promoListJson == null) {
            promoListJson = read("mock/promo_list.json");
        }
        return promoListJson;
    }

    private String dayStatusesFixture() throws IOException {
        if (dayStatusesJson == null) {
            dayStatusesJson = read("mock/day_statuses.json");
        }
        return dayStatusesJson;
    }

    private String storePromoSalesFixture() throws IOException {
        if (storePromoSalesJson == null) {
            storePromoSalesJson = read("mock/store_promo_sales.json");
        }
        return storePromoSalesJson;
    }

    private Response joy(Request request, int code, String message) {
        return json(request, code, joyErrorBody(request, code, message));
    }

    private String joyErrorBody(Request request, int statusCode, String message) {
        JsonObject body = new JsonObject();
        body.addProperty("statusCode", statusCode);
        body.addProperty("timestamp", Instant.now().toString());
        if (request != null) {
            body.addProperty("path", request.url().encodedPath());
        } else {
            body.addProperty("path", "/api/daily-sales-validator/validate-sales");
        }
        body.addProperty("message", message);
        return gson.toJson(body);
    }

    private void clearState() {
        synchronized (this) {
            idempotency.clear();
            submittedDays.clear();
            simulateOffline = false;
            simulate500 = false;
            simulate401 = false;
            simulateInvalid = false;
            simulateAlreadySubmitted = false;
            simulateFinalized = false;
            simulateBeingProcessed = false;
            simulate429 = false;
            delayMs = 0;
        }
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

    private static String text(JsonObject raw, String key) {
        if (!raw.has(key) || raw.get(key).isJsonNull()) {
            return "";
        }
        return raw.get(key).getAsString().trim();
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
        String rest = path;
        int api = rest.indexOf("/api/");
        if (api >= 0) {
            rest = rest.substring(api + 5);
        } else {
            int legacy = rest.indexOf("/v1/");
            if (legacy >= 0) {
                rest = rest.substring(legacy + 4);
            }
        }
        if (rest.startsWith("/")) {
            rest = rest.substring(1);
        }
        if (rest.endsWith("/")) {
            rest = rest.substring(0, rest.length() - 1);
        }
        return rest;
    }

    private static String httpMessage(int code) {
        switch (code) {
            case 200:
                return "OK";
            case 201:
                return "Created";
            case 400:
                return "Bad Request";
            case 401:
                return "Unauthorized";
            case 404:
                return "Not Found";
            case 409:
                return "Conflict";
            case 429:
                return "Too Many Requests";
            case 500:
                return "Internal Server Error";
            default:
                return "Error";
        }
    }

    private static final class StoredIdempotency {
        final String hash;
        final int httpCode;
        final String body;

        StoredIdempotency(String hash, int httpCode, String body) {
            this.hash = hash;
            this.httpCode = httpCode;
            this.body = body;
        }
    }

    private static final class CatalogItem {
        String itemId;
        String stockNo;
        String itemDesc;
        BigDecimal systemPrice;
    }
}