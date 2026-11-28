package com.macjim.saleskiosk.data.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.gson.Gson;
import com.macjim.saleskiosk.core.AppClock;
import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.core.Result;
import com.macjim.saleskiosk.data.api.dto.ApiErrorResponse;
import com.macjim.saleskiosk.data.api.dto.BatchResponse;
import com.macjim.saleskiosk.data.api.dto.ClearRequest;
import com.macjim.saleskiosk.data.api.dto.ClearResponse;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.data.db.entity.BusinessDayEntity;
import com.macjim.saleskiosk.data.db.entity.CashierEntity;
import com.macjim.saleskiosk.data.db.entity.ClearRequestEntity;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;
import com.macjim.saleskiosk.data.db.entity.SaleLineEntity;
import com.macjim.saleskiosk.data.repo.ConfigRepository;
import com.macjim.saleskiosk.data.repo.PullRunner;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.ZonedDateTime;
import java.util.UUID;

import okhttp3.MediaType;
import okhttp3.RequestBody;
import retrofit2.Response;

@RunWith(AndroidJUnit4.class)
public class PullApiTest {

    private static final MediaType JSON = MediaType.parse("application/json");
    private static final String GOOD_BATCH = "{"
            + "\"idempotency_key\":\"11111111-1111-4111-8111-111111111111\","
            + "\"store_code\":\"SJDM\",\"business_date\":\"2026-11-25\",\"week_key\":\"2026-W48\","
            + "\"device_id\":\"device\",\"app_version\":\"3.0.0\",\"source\":\"barcode_kiosk\","
            + "\"cashier_id\":\"C-01\",\"submitted_at\":\"2026-11-25T20:05:00+08:00\","
            + "\"submitted_by\":\"MASTER_PIN\",\"config_version\":17,"
            + "\"promos\":[{\"promo_code\":\"P-018\",\"day_off\":false,"
            + "\"closed_at\":\"2026-11-25T19:58:40+08:00\",\"line_count\":1,\"qty_total\":1,"
            + "\"gross_total\":\"10.00\",\"discount_total\":\"0.00\",\"net_total\":\"10.00\","
            + "\"manual_total\":null,\"recon\":{\"total\":\"10.00\",\"cash\":\"10.00\",\"card\":\"0.00\"},"
            + "\"lines\":[{\"line_id\":\"9a0e6b1c-5d2f-4c3a-8e71-2b9f0a1c3d4e\",\"seq\":1,"
            + "\"item_id\":\"itm_88213\",\"barcode\":\"0000017799132\",\"stock_no\":\"C-83-264AM\","
            + "\"item_name\":\"C-83-264AM - BR-LV/MED\",\"brand_code\":\"MCJIM\",\"category_code\":\"BAG\","
            + "\"category_name\":\"Bag\",\"qty\":1,\"system_price\":\"10.00\",\"unit_price\":\"10.00\","
            + "\"discount_pct\":0,\"discount_amount\":\"0.00\",\"line_total\":\"10.00\","
            + "\"customer_status\":\"NEW\",\"customer_profile\":\"\",\"entry_method\":\"SCAN\","
            + "\"source\":\"barcode_kiosk\",\"unknown_item\":false,"
            + "\"created_at\":\"2026-11-25T14:02:11+08:00\",\"updated_at\":\"2026-11-25T14:02:11+08:00\"}]}],"
            + "\"batch_totals\":{\"qty_total\":1,\"net_total\":\"10.00\",\"cash\":\"10.00\",\"card\":\"0.00\"}}";

    private AppDatabase db;
    private KioskApi api;
    private MockApiInterceptor mock;
    private PullRunner runner;
    private final Gson gson = ApiClient.gson();
    private final AppClock clock = () -> ZonedDateTime.of(2026, 11, 28, 12, 0, 0, 0, BusinessDates.MANILA);

    @Before
    public void open() {
        Context context = ApplicationProvider.getApplicationContext();
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase.class)
                .addCallback(AppDatabase.SEED)
                .allowMainThreadQueries()
                .build();
        api = ApiClient.create(context, new DeviceTokenStore(context), () -> "device-test",
                "https://kiosk.invalid/api/kiosk/v1/");
        mock = MockApiInterceptor.newest();
        mock.resetState();
        runner = new PullRunner(api, db, clock);
    }

    @After
    public void close() {
        mock.setSimulate401(false);
        db.close();
    }

    @Test
    public void pullSavesConfigItemsAndDayStatus() {
        PromoEntity local = new PromoEntity();
        local.promoCode = "P-LOCAL";
        local.displayName = "LOCAL";
        local.fullName = "Local only";
        local.role = "MEMBER";
        local.localOnly = true;
        db.configDao().upsertPromos(java.util.Collections.singletonList(local));

        PromoDayEntity open = new PromoDayEntity();
        open.businessDate = "2026-11-25";
        open.promoCode = "P-021";
        open.status = "OPEN";
        open.updatedAt = 1L;
        db.promoDayDao().upsert(open);

        Result<String> pulled = runner.run();
        assertTrue(pulled.isOk());

        assertEquals("MCJIM LEATHER GALLERY", db.configDao().getStore().storeName);
        assertEquals("SJDM", db.configDao().getStore().storeCode);
        assertEquals(17, db.configDao().getStore().configVersion);
        assertEquals(MockApiInterceptor.ETAG, db.configDao().getStore().etag);
        assertEquals(6, countServerPromos());
        assertEquals("LOCAL", findPromo("P-LOCAL").displayName);
        assertTrue(findPromo("P-LOCAL").localOnly);
        assertEquals("April Palanca", findCashier("C-01").name);
        assertTrue(db.itemDao().count() >= 60);
        assertEquals("0000017799132", db.itemDao().findExact("0000017799132").barcode);
        assertEquals(499900L, db.itemDao().findExact("0000017799132").systemPriceCents);
        assertEquals("2026-11-25T18:40:00+08:00", db.settingDao().get(SettingKeys.ITEMS_UPDATED_SINCE));

        BusinessDayEntity day = db.businessDayDao().get("2026-11-25");
        assertEquals("AWAITING_PORTAL_DATA", day.serverDayStatus);
        assertEquals("2026-W48", day.weekKey);
        PromoDayEntity sent = db.promoDayDao().get("2026-11-25", "P-014");
        assertEquals("SENT", sent.status);
        assertTrue(sent.locked);
        assertEquals(Long.valueOf(994810L), sent.serverTotalCents);
        PromoDayEntity kept = db.promoDayDao().get("2026-11-25", "P-021");
        assertEquals("OPEN", kept.status);
        assertFalse(kept.locked);

        Result<Boolean> again = new ConfigRepository(api, db).pull();
        assertTrue(String.valueOf(again.error), again.isOk());
        assertFalse(again.value);
    }

    @Test
    public void batchRejectsBadReconThenAcceptsAndDetectsDuplicate() throws Exception {
        Response<BatchResponse> bad = api.postBatch("bad-key", RequestBody.create(GOOD_BATCH.replace("\"card\":\"0.00\"", "\"card\":\"1.00\""), JSON)).execute();
        assertEquals(422, bad.code());
        ApiErrorResponse error = gson.fromJson(bad.errorBody().string(), ApiErrorResponse.class);
        assertEquals("VALIDATION_FAILED", error.error.code);
        assertEquals("RECON_MISMATCH", error.error.details.get(0).code);

        Response<BatchResponse> created = api.postBatch("11111111-1111-4111-8111-111111111111",
                RequestBody.create(GOOD_BATCH, JSON)).execute();
        assertEquals(201, created.code());
        assertNotNull(created.body());
        assertEquals(1, created.body().revision);
        assertTrue(created.body().promos.get(0).locked);

        Response<BatchResponse> duplicate = api.postBatch("11111111-1111-4111-8111-111111111111",
                RequestBody.create(GOOD_BATCH, JSON)).execute();
        assertEquals(409, duplicate.code());
        ApiErrorResponse replay = gson.fromJson(duplicate.errorBody().string(), ApiErrorResponse.class);
        assertEquals("DUPLICATE_SUBMISSION", replay.error.code);
        assertEquals(created.body().batchId, replay.originalResult.batchId);
    }

    @Test
    public void unauthorizedStopsAndSetsAuthRequired() {
        mock.setSimulate401(true);
        Result<String> pulled = runner.run();
        assertFalse(pulled.isOk());
        assertEquals("unauthorized", pulled.error);
        assertEquals("true", db.settingDao().get(SettingKeys.AUTH_REQUIRED));
    }

    @Test
    public void approvedClearDeletesWeekLines() throws Exception {
        assertTrue(runner.run().isOk());

        BusinessDayEntity extra = new BusinessDayEntity();
        extra.businessDate = "2026-11-26";
        extra.weekKey = "2026-W48";
        db.businessDayDao().upsert(extra);
        PromoDayEntity promo = new PromoDayEntity();
        promo.businessDate = "2026-11-26";
        promo.promoCode = "P-018";
        promo.status = "OPEN";
        promo.updatedAt = 1L;
        db.promoDayDao().upsert(promo);
        SaleLineEntity line = new SaleLineEntity();
        line.lineId = UUID.randomUUID().toString();
        line.businessDate = "2026-11-26";
        line.promoCode = "P-018";
        line.seq = 1;
        line.barcode = "0000017799132";
        line.stockNo = "C-83";
        line.itemName = "Bag";
        line.brandCode = "MCJIM";
        line.categoryName = "Bag";
        line.qty = 1;
        line.unitPriceCents = 100;
        line.lineTotalCents = 100;
        line.customerStatus = "NEW";
        db.saleLineDao().insert(line);

        ClearRequest body = new ClearRequest();
        body.idempotencyKey = "c0ffee00-1111-4222-8333-444455556666";
        body.deviceId = "device-test";
        body.requestedAt = "2026-11-30T21:00:00+08:00";
        body.masterPinVerified = true;
        body.reason = "End of week archive";
        Response<ClearResponse> posted = api.clearWeek("SJDM", "2026-W48", body.idempotencyKey, body).execute();
        assertEquals(202, posted.code());

        ClearRequestEntity queued = new ClearRequestEntity();
        queued.idempotencyKey = body.idempotencyKey;
        queued.weekKey = "2026-W48";
        queued.requestId = posted.body().requestId;
        queued.status = "PENDING_APPROVAL";
        queued.reason = body.reason;
        queued.createdAt = 1L;
        queued.updatedAt = 1L;
        db.clearRequestDao().upsert(queued);
        mock.approveRequest(posted.body().requestId);

        Result<String> second = runner.run();
        assertTrue(String.valueOf(second.error), second.isOk());
        assertEquals("APPROVED", db.clearRequestDao().get(body.idempotencyKey).status);
        assertTrue(db.businessDayDao().get("2026-11-26").archived);
        assertTrue(db.saleLineDao().linesForDate("2026-11-26").isEmpty());
        assertNull(db.promoDayDao().get("2026-11-26", "P-018"));
    }

    private int countServerPromos() {
        int count = 0;
        for (PromoEntity promo : db.configDao().promos()) {
            if (!promo.localOnly) {
                count++;
            }
        }
        return count;
    }

    private PromoEntity findPromo(String code) {
        for (PromoEntity promo : db.configDao().promos()) {
            if (code.equals(promo.promoCode)) {
                return promo;
            }
        }
        return null;
    }

    private CashierEntity findCashier(String id) {
        for (CashierEntity cashier : db.configDao().cashiers()) {
            if (id.equals(cashier.cashierId)) {
                return cashier;
            }
        }
        return null;
    }
}
