package com.macjim.saleskiosk.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.pm.ApplicationInfo;

import com.macjim.saleskiosk.core.Hashing;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class SettingsRulesTest {

    @Test
    public void tokenUrlAndPairing() {
        assertEquals("", SettingsRules.maskToken(""));
        assertEquals("••••q9", SettingsRules.maskToken("kdt_live_7Ycq9"));
        assertEquals("https://staging.example/api/kiosk/v1/",
                SettingsRules.baseUrl("https://staging.example/api/kiosk/v1", true));
        assertNull(SettingsRules.baseUrl("http://staging.example/api/", true));
        assertNull(SettingsRules.baseUrl("http://10.0.2.2:8080/", false));
        assertTrue(SettingsRules.pairingCode("483920"));
        assertFalse(SettingsRules.pairingCode("48392"));
        assertFalse(SettingsRules.pairingCode("4839201"));
        assertEquals("kdt_test", SettingsRules.pastedToken(" kdt_test "));
        assertNull(SettingsRules.pastedToken("••••q9"));
        assertNull(SettingsRules.pastedToken(""));
    }

    @Test
    public void pinChangeAndDefaults() {
        assertNull(SettingsRules.pinProblem("1234", "4321", "4321"));
        assertEquals("digits", SettingsRules.pinProblem("123", "4321", "4321"));
        assertEquals("mismatch", SettingsRules.pinProblem("1234", "4321", "4322"));
        assertTrue(SettingsRules.differentPins("1234", "9999"));
        assertFalse(SettingsRules.differentPins("1234", "1234"));
        Hashing.PinHash system = Hashing.hashPin("1234");
        Hashing.PinHash master = Hashing.hashPin("9999");
        assertTrue(SettingsRules.defaultsInUse(system.saltB64, system.hashB64,
                master.saltB64, master.hashB64, system.iterations));
        Hashing.PinHash changed = Hashing.hashPin("2222");
        assertFalse(SettingsRules.defaultsInUse(changed.saltB64, changed.hashB64,
                master.saltB64, master.hashB64, changed.iterations));
    }

    @Test
    public void storePromosIdleAndMaintenance() {
        assertTrue(SettingsRules.storeEditable(true, true));
        assertTrue(SettingsRules.storeEditable(false, false));
        assertFalse(SettingsRules.storeEditable(false, true));
        List<PromoEntity> promos = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            PromoEntity promo = new PromoEntity();
            promo.promoCode = "P-" + i;
            promo.active = i != 3;
            promos.add(promo);
        }
        assertEquals(8, SettingsRules.shownPromos(promos).size());
        assertEquals("P-0", SettingsRules.shownPromos(promos).get(0).promoCode);
        assertNull(SettingsRules.idle(60, 300));
        assertEquals("order", SettingsRules.idle(300, 60));
        assertEquals("range", SettingsRules.idle(5, 300));
        long now = 1_000L;
        assertTrue(SettingsRules.maintenanceActive(now, now + SettingsRules.MAINTENANCE_MS));
        assertFalse(SettingsRules.maintenanceActive(now + SettingsRules.MAINTENANCE_MS, now + SettingsRules.MAINTENANCE_MS));
        assertTrue(SettingsRules.canRemoveOwner(true, 0));
        assertTrue(SettingsRules.canRemoveOwner(false, ApplicationInfo.FLAG_TEST_ONLY));
        assertFalse(SettingsRules.canRemoveOwner(false, 0));
    }
}
