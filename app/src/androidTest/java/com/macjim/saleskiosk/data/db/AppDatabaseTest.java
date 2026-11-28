package com.macjim.saleskiosk.data.db;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.macjim.saleskiosk.core.Hashing;
import com.macjim.saleskiosk.data.LockedException;
import com.macjim.saleskiosk.data.db.entity.BrandEntity;
import com.macjim.saleskiosk.data.db.entity.BusinessDayEntity;
import com.macjim.saleskiosk.data.db.entity.ItemEntity;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;
import com.macjim.saleskiosk.data.db.entity.SaleLineEntity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

@RunWith(AndroidJUnit4.class)
public class AppDatabaseTest {

    private AppDatabase db;

    @Before
    public void open() {
        Context context = ApplicationProvider.getApplicationContext();
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase.class)
                .addCallback(AppDatabase.SEED)
                .allowMainThreadQueries()
                .build();
    }

    @After
    public void close() {
        db.close();
    }

    @Test
    public void seedsPinHashesAndDeviceId() {
        String iterations = db.settingDao().get(SettingKeys.PIN_ITERATIONS);
        assertEquals(Integer.toString(Hashing.ITERATIONS), iterations);
        int rounds = Integer.parseInt(iterations);

        assertTrue(Hashing.verify("1234",
                db.settingDao().get(SettingKeys.SYSTEM_PIN_SALT),
                db.settingDao().get(SettingKeys.SYSTEM_PIN_HASH),
                rounds));
        assertTrue(Hashing.verify("9999",
                db.settingDao().get(SettingKeys.MASTER_PIN_SALT),
                db.settingDao().get(SettingKeys.MASTER_PIN_HASH),
                rounds));
        UUID.fromString(db.settingDao().get(SettingKeys.DEVICE_ID));
        assertEquals("60", db.settingDao().get(SettingKeys.DIM_AFTER_SEC));
        assertEquals("300", db.settingDao().get(SettingKeys.LOCK_AFTER_SEC));
    }

    @Test
    public void countOpenEntriesIgnoresEmptyAndClosed() {
        promoDay("2026-11-25", "P-1", "OPEN", false);
        promoDay("2026-11-25", "P-2", "OPEN", false);
        promoDay("2026-11-24", "P-1", "OPEN", true);
        promoDay("2026-11-23", "P-3", "CLOSED", true);
        line("2026-11-25", "P-1", 1);
        line("2026-11-24", "P-1", 1);
        line("2026-11-23", "P-3", 1);

        assertEquals(1, db.promoDayDao().countOpenEntries());
        assertEquals(1, db.saleLineDao().countLines("2026-11-25", "P-1"));
        assertEquals(2, db.saleLineDao().nextSeq("2026-11-25", "P-1"));
    }

    @Test
    public void sentPromoRejectsLineWrites() {
        promoDay("2026-11-25", "P-1", "SENT", true);
        try {
            line("2026-11-25", "P-1", 1);
            fail("expected LockedException");
        } catch (LockedException expected) {
            assertEquals(0, db.saleLineDao().countLines("2026-11-25", "P-1"));
        }
    }

    @Test
    public void barcodeLookupKeepsStoredLeadingZeros() {
        ItemEntity item = new ItemEntity();
        item.itemId = "itm_1";
        item.barcode = "0000017799132";
        item.stockNo = "C-83-264AM";
        item.name = "C-83-264AM - BR-LV/MED";
        item.nameLc = "c-83-264am - br-lv/med";
        item.active = true;
        db.itemDao().upsertAll(Collections.singletonList(item));

        ItemEntity found = db.itemDao().findByBarcode("17799132");
        assertNotNull(found);
        assertEquals("0000017799132", found.barcode);
        assertEquals(1, db.itemDao().count());
        assertEquals(1, db.itemDao().search("C-83", 20).size());
    }

    @Test
    public void linesForDateFollowBrandThenPromoOrder() {
        BrandEntity mcjim = new BrandEntity();
        mcjim.brandCode = "MCJIM";
        mcjim.name = "MCJIM";
        BrandEntity monte = new BrandEntity();
        monte.brandCode = "MONTEGANI";
        monte.name = "MONTEGANI";
        db.configDao().upsertBrands(Arrays.asList(monte, mcjim));

        PromoEntity first = new PromoEntity();
        first.promoCode = "P-2";
        first.displayName = "B";
        first.sortOrder = 2;
        PromoEntity second = new PromoEntity();
        second.promoCode = "P-1";
        second.displayName = "A";
        second.sortOrder = 1;
        db.configDao().upsertPromos(Arrays.asList(first, second));

        promoDay("2026-11-25", "P-1", "OPEN", false);
        promoDay("2026-11-25", "P-2", "OPEN", false);
        SaleLineEntity monteLine = line("2026-11-25", "P-2", 1);
        monteLine.brandCode = "MONTEGANI";
        db.saleLineDao().update(monteLine);
        SaleLineEntity mcjimLine = line("2026-11-25", "P-1", 1);
        mcjimLine.brandCode = "MCJIM";
        db.saleLineDao().update(mcjimLine);

        assertEquals("MCJIM", db.saleLineDao().linesForDate("2026-11-25").get(0).brandCode);
        assertEquals("MONTEGANI", db.saleLineDao().linesForDate("2026-11-25").get(1).brandCode);
    }

    @Test
    public void weekTotalsIncludeRecon() {
        BusinessDayEntity day = new BusinessDayEntity();
        day.businessDate = "2026-11-25";
        day.weekKey = "2026-W48";
        db.businessDayDao().upsert(day);
        promoDay("2026-11-25", "P-1", "AWAIT_RECON", true);
        PromoDayEntity promo = db.promoDayDao().get("2026-11-25", "P-1");
        promo.reconCashCents = 1000L;
        promo.reconCardCents = 2500L;
        promo.status = "AWAIT_RECON";
        promo.closed = true;
        db.promoDayDao().upsert(promo);
        SaleLineEntity saved = line("2026-11-25", "P-1", 2);
        saved.lineTotalCents = 3500L;
        db.saleLineDao().update(saved);

        WeekTotals totals = db.saleLineDao().weekTotals("2026-W48");
        assertEquals(2, totals.qty);
        assertEquals(3500L, totals.netCents);
        assertEquals(1000L, totals.cashCents);
        assertEquals(2500L, totals.cardCents);
        assertEquals(3500L, db.saleLineDao().sumForDate("2026-11-25"));
    }

    @Test
    public void observeDayCountsLines() throws Exception {
        promoDay("2026-11-25", "P-1", "OPEN", false);
        line("2026-11-25", "P-1", 1);
        AtomicReference<PromoDayWithTotals> row = new AtomicReference<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                db.promoDayDao().observeDay("2026-11-25").observeForever(list -> {
                    if (list != null && !list.isEmpty()) {
                        row.set(list.get(0));
                    }
                }));
        long deadline = System.currentTimeMillis() + 5000;
        while (row.get() == null && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        assertNotNull(row.get());
        assertEquals(1, row.get().lineCount);
        assertEquals(1, row.get().qty);
        assertNull(db.promoDayDao().get("2026-11-25", "missing"));
    }

    private void promoDay(String date, String code, String status, boolean closed) {
        PromoDayEntity day = new PromoDayEntity();
        day.businessDate = date;
        day.promoCode = code;
        day.status = status;
        day.closed = closed;
        day.locked = "SENT".equals(status) || "PENDING".equals(status);
        day.updatedAt = 1L;
        db.promoDayDao().upsert(day);
    }

    private SaleLineEntity line(String date, String code, int qty) {
        SaleLineEntity line = new SaleLineEntity();
        line.lineId = UUID.randomUUID().toString();
        line.businessDate = date;
        line.promoCode = code;
        line.seq = db.saleLineDao().nextSeq(date, code);
        line.barcode = "0000017799132";
        line.stockNo = "C-83";
        line.itemName = "Bag";
        line.brandCode = "MCJIM";
        line.categoryName = "Bag";
        line.qty = qty;
        line.unitPriceCents = 100;
        line.lineTotalCents = 100L * qty;
        line.customerStatus = "NEW";
        line.entryMethod = "MANUAL";
        db.saleLineDao().insert(line);
        return line;
    }
}
