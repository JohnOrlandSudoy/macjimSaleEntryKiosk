package com.macjim.saleskiosk.data.repo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.macjim.saleskiosk.core.AppClock;
import com.macjim.saleskiosk.core.Result;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.entity.AuditLogEntity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.ZonedDateTime;
import java.util.concurrent.atomic.AtomicReference;

@RunWith(AndroidJUnit4.class)
public class PinRepositorySeedTest {

    private AppDatabase db;
    private PinRepository repository;

    @Before
    public void open() {
        Context context = ApplicationProvider.getApplicationContext();
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase.class)
                .addCallback(AppDatabase.SEED)
                .allowMainThreadQueries()
                .build();
        AppClock clock = () -> ZonedDateTime.parse("2026-11-25T20:05:00+08:00");
        repository = new PinRepository(db.settingDao(), db.auditDao(), clock, Runnable::run, Runnable::run);
    }

    @After
    public void close() {
        db.close();
    }

    @Test
    public void seededPinsMatchTheRepository() {
        assertTrue(check(repository::verifySystem, "1234").value);
        assertFalse(check(repository::verifySystem, "9999").value);
        assertTrue(check(repository::verifyMaster, "9999").value);
        assertFalse(check(repository::verifyMaster, "1234").value);
        for (AuditLogEntity row : db.auditDao().latest()) {
            assertFalse(row.detail.contains("1234"));
            assertFalse(row.detail.contains("9999"));
        }
        assertEquals(PinRepository.PIN_FAIL, db.auditDao().latest().get(0).type);
    }

    private interface Check {
        void run(String pin, PinRepository.Callback callback);
    }

    private static Result<Boolean> check(Check check, String pin) {
        AtomicReference<Result<Boolean>> result = new AtomicReference<>();
        check.run(pin, result::set);
        return result.get();
    }
}
