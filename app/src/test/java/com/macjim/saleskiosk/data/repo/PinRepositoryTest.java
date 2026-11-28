package com.macjim.saleskiosk.data.repo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.macjim.saleskiosk.core.AppClock;
import com.macjim.saleskiosk.core.Hashing;
import com.macjim.saleskiosk.core.Result;
import com.macjim.saleskiosk.data.db.SettingKeys;
import com.macjim.saleskiosk.data.db.dao.AuditDao;
import com.macjim.saleskiosk.data.db.dao.SettingDao;
import com.macjim.saleskiosk.data.db.entity.AuditLogEntity;

import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import java.time.ZonedDateTime;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;

public class PinRepositoryTest {

    private SettingDao settings;
    private AuditDao audit;
    private PinRepository repository;

    @Before
    public void setUp() {
        settings = org.mockito.Mockito.mock(SettingDao.class);
        audit = org.mockito.Mockito.mock(AuditDao.class);
        Hashing.PinHash system = Hashing.hashPin("1234");
        Hashing.PinHash master = Hashing.hashPin("9999");
        when(settings.get(SettingKeys.SYSTEM_PIN_HASH)).thenReturn(system.hashB64);
        when(settings.get(SettingKeys.SYSTEM_PIN_SALT)).thenReturn(system.saltB64);
        when(settings.get(SettingKeys.MASTER_PIN_HASH)).thenReturn(master.hashB64);
        when(settings.get(SettingKeys.MASTER_PIN_SALT)).thenReturn(master.saltB64);
        when(settings.get(SettingKeys.PIN_ITERATIONS)).thenReturn(Integer.toString(Hashing.ITERATIONS));
        AppClock clock = () -> ZonedDateTime.parse("2026-11-25T20:05:00+08:00");
        Executor direct = Runnable::run;
        repository = new PinRepository(settings, audit, clock, direct, direct);
    }

    @Test
    public void systemPinUnlocksAndMasterDoesNot() {
        assertTrue(await(repository::verifySystem, "1234").value);
        assertFalse(await(repository::verifySystem, "9999").value);
        assertTrue(await(repository::verifyMaster, "9999").value);
        assertFalse(await(repository::verifySystem, "0000").value);
    }

    @Test
    public void failureIsAuditedWithoutThePin() {
        assertFalse(await(repository::verifySystem, "0000").value);
        ArgumentCaptor<AuditLogEntity> captor = ArgumentCaptor.forClass(AuditLogEntity.class);
        verify(audit).insert(captor.capture());
        assertEquals(PinRepository.PIN_FAIL, captor.getValue().type);
        assertEquals("system", captor.getValue().detail);
        assertFalse(captor.getValue().detail.contains("0000"));
    }

    @Test
    public void missingHashIsStorageAndWritesNoAudit() {
        when(settings.get(SettingKeys.SYSTEM_PIN_HASH)).thenReturn(null);
        Result<Boolean> result = await(repository::verifySystem, "1234");
        assertFalse(result.isOk());
        assertEquals(PinRepository.STORAGE, result.error);
        verify(audit, never()).insert(any());
    }

    private interface Check {
        void run(String pin, PinRepository.Callback callback);
    }

    private static Result<Boolean> await(Check check, String pin) {
        AtomicReference<Result<Boolean>> result = new AtomicReference<>();
        check.run(pin, result::set);
        return result.get();
    }
}
