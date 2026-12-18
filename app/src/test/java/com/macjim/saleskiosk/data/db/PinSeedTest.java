package com.macjim.saleskiosk.data.db;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.macjim.saleskiosk.data.db.dao.SettingDao;
import com.macjim.saleskiosk.data.db.entity.SettingEntity;

import org.junit.Test;
import org.mockito.ArgumentCaptor;

public class PinSeedTest {

    @Test
    public void ensureDefaultsWritesPinsWhenMissing() {
        SettingDao settings = mock(SettingDao.class);
        when(settings.get(SettingKeys.SYSTEM_PIN_SALT)).thenReturn(null);
        when(settings.get(SettingKeys.SYSTEM_PIN_HASH)).thenReturn(null);
        when(settings.get(SettingKeys.PIN_ITERATIONS)).thenReturn(null);
        when(settings.get(SettingKeys.DEVICE_ID)).thenReturn(null);
        when(settings.get(SettingKeys.DIM_AFTER_SEC)).thenReturn(null);
        when(settings.get(SettingKeys.LOCK_AFTER_SEC)).thenReturn(null);
        when(settings.get(SettingKeys.AUTH_REQUIRED)).thenReturn(null);
        when(settings.get(SettingKeys.API_BASE_URL)).thenReturn(null);
        when(settings.get(SettingKeys.ITEMS_UPDATED_SINCE)).thenReturn(null);
        when(settings.get(SettingKeys.LAST_SUCCESS_POST_AT)).thenReturn(null);
        when(settings.get(SettingKeys.LAST_PULL_AT)).thenReturn(null);
        when(settings.get(SettingKeys.ARMED_PROMO)).thenReturn(null);
        when(settings.get(SettingKeys.SCANNER_DESCRIPTOR)).thenReturn(null);

        assertTrue(PinSeed.needsDefaults(settings));
        PinSeed.ensureDefaults(settings);

        ArgumentCaptor<SettingEntity> captor = ArgumentCaptor.forClass(SettingEntity.class);
        verify(settings, org.mockito.Mockito.atLeast(5)).put(captor.capture());
        boolean sawSystemHash = false;
        boolean sawIterations = false;
        for (SettingEntity row : captor.getAllValues()) {
            if (SettingKeys.SYSTEM_PIN_HASH.equals(row.key)) {
                sawSystemHash = true;
                assertFalse(row.value == null || row.value.isEmpty());
            }
            if (SettingKeys.PIN_ITERATIONS.equals(row.key)) {
                sawIterations = true;
                assertEquals(Integer.toString(com.macjim.saleskiosk.core.Hashing.ITERATIONS), row.value);
            }
        }
        assertTrue(sawSystemHash);
        assertTrue(sawIterations);
    }

    @Test
    public void ensureDefaultsIsNoOpWhenPinsExist() {
        SettingDao settings = mock(SettingDao.class);
        when(settings.get(SettingKeys.SYSTEM_PIN_SALT)).thenReturn("salt");
        when(settings.get(SettingKeys.SYSTEM_PIN_HASH)).thenReturn("hash");
        when(settings.get(SettingKeys.PIN_ITERATIONS)).thenReturn("120000");

        assertFalse(PinSeed.needsDefaults(settings));
        PinSeed.ensureDefaults(settings);
        verify(settings, never()).put(any(SettingEntity.class));
    }
}
