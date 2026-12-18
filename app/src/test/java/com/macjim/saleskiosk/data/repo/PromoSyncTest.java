package com.macjim.saleskiosk.data.repo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.reflect.TypeToken;
import com.macjim.saleskiosk.data.api.ApiClient;
import com.macjim.saleskiosk.data.api.dto.PromoListItemDto;
import com.macjim.saleskiosk.data.api.dto.PromoListStoreDto;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;

import org.junit.Test;

import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class PromoSyncTest {

    @Test
    public void promoListSortsHeadBeforeMemberThenByName() {
        String raw = "[{\"promo_assigned\":\"SNE\",\"promos\":["
                + "{\"promo_code\":\"2\",\"promo_name\":\"Zed\",\"promo_position\":\"MEMBER\"},"
                + "{\"promo_code\":\"1\",\"promo_name\":\"Ann\",\"promo_position\":\"HEAD\"},"
                + "{\"promo_code\":\"3\",\"promo_name\":\"Bob\",\"promo_position\":\"MEMBER\"},"
                + "{\"promo_code\":\"4\",\"promo_name\":\"Bea\",\"promo_position\":\"HEAD\"}]}]";
        Type type = new TypeToken<List<PromoListStoreDto>>() {
        }.getType();
        List<PromoListStoreDto> stores = ApiClient.gson().fromJson(raw, type);
        List<PromoListItemDto> forStore = PromoSync.forStore(stores, "SNE");
        assertNotNull(forStore);
        List<PromoListItemDto> sorted = PromoSync.sortServer(forStore);
        assertEquals("Ann", sorted.get(0).promoName);
        assertEquals("HEAD", sorted.get(0).promoPosition);
        assertEquals("Bea", sorted.get(1).promoName);
        assertEquals("HEAD", sorted.get(1).promoPosition);
        assertEquals("Bob", sorted.get(2).promoName);
        assertEquals("Zed", sorted.get(3).promoName);
        List<PromoEntity> mapped = PromoSync.mapSorted(sorted);
        assertEquals(1, mapped.get(0).sortOrder);
        assertEquals("HEAD", mapped.get(0).role);
        assertFalse(mapped.get(0).localOnly);
    }

    @Test
    public void offlineCacheKeepsLocalOnlyAndLinedPromosWhenServerOmitsThem() {
        PromoEntity local = entity("L-01", "Local", "MEMBER", true, true);
        PromoEntity lined = entity("188660", "Old Head", "HEAD", true, false);
        PromoEntity gone = entity("GONE", "Gone", "MEMBER", true, false);
        PromoEntity server = entity("188661", "New Member", "MEMBER", true, false);
        Set<String> withLines = new HashSet<>(Collections.singletonList("188660"));
        List<PromoEntity> merged = PromoSync.merge(
                Arrays.asList(local, lined, gone),
                Collections.singletonList(server),
                withLines);
        assertEquals(3, merged.size());
        assertEquals("188660", merged.get(0).promoCode);
        assertEquals("L-01", merged.get(1).promoCode);
        assertTrue(merged.get(1).localOnly);
        assertEquals("188661", merged.get(2).promoCode);
        boolean hasGone = false;
        for (PromoEntity row : merged) {
            if ("GONE".equals(row.promoCode)) {
                hasGone = true;
            }
        }
        assertFalse(hasGone);
    }

    @Test
    public void syncDoesNotWipePromosThatHaveSalesLines() {
        PromoEntity kept = entity("KEEP", "Keep Me", "HEAD", true, false);
        List<PromoEntity> merged = PromoSync.merge(
                Collections.singletonList(kept),
                Collections.emptyList(),
                new HashSet<>(Collections.singletonList("KEEP")));
        assertEquals(1, merged.size());
        assertEquals("KEEP", merged.get(0).promoCode);
        assertTrue(merged.get(0).active);
    }

    @Test
    public void duplicateManualCodesAreBlocked() {
        Set<String> existing = new HashSet<>(Collections.singletonList("188660"));
        assertEquals(PromoSync.ManualProblem.DUPLICATE,
                PromoSync.manualProblem("188660", "Name", "MEMBER", true, existing, 1, false));
        assertNull(PromoSync.manualProblem("188661", "Name", "MEMBER", true, existing, 1, false));
        assertEquals(PromoSync.ManualProblem.LENGTH,
                PromoSync.manualProblem("123456789012345678901", "Name", "HEAD", true, existing, 1, false));
        assertEquals(PromoSync.ManualProblem.CAP,
                PromoSync.manualProblem("NEW", "Name", "HEAD", true, existing, 8, false));
    }

    @Test
    public void syncedTodayUsesIsoDatePrefix() {
        assertTrue(PromoSync.syncedToday("2026-12-18", "2026-12-18"));
        assertFalse(PromoSync.syncedToday("2026-12-17", "2026-12-18"));
        assertFalse(PromoSync.syncedToday(null, "2026-12-18"));
    }

    private static PromoEntity entity(String code, String name, String role, boolean active, boolean localOnly) {
        PromoEntity row = new PromoEntity();
        row.promoCode = code;
        row.displayName = name;
        row.fullName = name;
        row.role = role;
        row.active = active;
        row.localOnly = localOnly;
        row.sortOrder = 1;
        return row;
    }
}
