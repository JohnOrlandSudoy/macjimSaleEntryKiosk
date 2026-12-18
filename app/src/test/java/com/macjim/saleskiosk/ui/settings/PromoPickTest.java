package com.macjim.saleskiosk.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;
import com.macjim.saleskiosk.ui.settings.PromoPick.Choice;
import com.macjim.saleskiosk.ui.settings.PromoPick.DayMark;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PromoPickTest {

    @Test
    public void listedPromosAreActiveAndNotAlreadyOnTheDate() {
        Map<String, DayMark> days = new HashMap<>();
        days.put("P-014", new DayMark(false, false, 0, "SENT"));
        days.put("P-018", new DayMark(false, false, 0, "OPEN"));
        days.put("P-021", new DayMark(true, false, 0, "OPEN"));
        List<Choice> choices = PromoPick.available(Arrays.asList(
                promo("P-014", "L.SABUS", true, 1),
                promo("P-018", "E.PEREZ", true, 2),
                promo("P-021", "AILEEN", true, 3),
                promo("P-099", "OLD", false, 4),
                promo("P-030", "A.SOTERNA", true, 5)), days);
        assertEquals(2, choices.size());
        assertEquals("P-018", choices.get(0).code);
        assertEquals("P-030", choices.get(1).code);
    }

    @Test
    public void pinWritesAnEmptyOpenCard() {
        PromoDayEntity created = PromoPick.pinnedDay(null, "2026-11-28", "P-018", 10L);
        assertEquals("OPEN", created.status);
        assertTrue(created.pinned);
        assertFalse(created.locked);
        assertFalse(created.dayOff);
        assertEquals(0, created.serverQty == null ? 0 : created.serverQty.intValue());

        PromoDayEntity existing = new PromoDayEntity();
        existing.businessDate = "2026-11-28";
        existing.promoCode = "P-018";
        existing.status = "OPEN";
        existing.pinned = false;
        PromoDayEntity pinned = PromoPick.pinnedDay(existing, "2026-11-28", "P-018", 11L);
        assertEquals("OPEN", pinned.status);
        assertTrue(pinned.pinned);
        assertEquals(11L, pinned.updatedAt);
    }

    @Test
    public void mockPromoMustBeNewAndNamed() {
        assertEquals("name", PromoPick.validateNew("P-040", "  ", "MEMBER", "MCJIM", true, false));
        assertEquals("code", PromoPick.validateNew("bad code", "TEST", "MEMBER", "MCJIM", true, false));
        assertEquals("taken", PromoPick.validateNew("p-014", "TEST", "MEMBER", "MCJIM", true, true));
        assertEquals("brand", PromoPick.validateNew("P-040", "TEST", "MEMBER", "", true, false));
        assertNull(PromoPick.validateNew("p-040", "TEST", "MEMBER", "MCJIM", true, false));
        PromoEntity created = PromoPick.localPromo("p-040", " TEST ", "MEMBER", "MCJIM", 7);
        assertEquals("P-040", created.promoCode);
        assertEquals("TEST", created.displayName);
        assertTrue(created.localOnly);
        assertTrue(created.active);
        assertEquals(7, created.sortOrder);
    }

    @Test
    public void oldDatesCannotBePinned() {
        LocalDate today = LocalDate.of(2026, 11, 28);
        assertNull(PromoPick.dateBlock(today, today, 7));
        assertEquals("date", PromoPick.dateBlock(today.minusMonths(2).minusDays(1), today, 7));
    }

    private static PromoEntity promo(String code, String name, boolean active, int order) {
        PromoEntity promo = new PromoEntity();
        promo.promoCode = code;
        promo.displayName = name;
        promo.active = active;
        promo.sortOrder = order;
        return promo;
    }
}
