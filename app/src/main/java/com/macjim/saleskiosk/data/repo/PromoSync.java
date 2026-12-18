package com.macjim.saleskiosk.data.repo;

import com.macjim.saleskiosk.data.api.dto.PromoListItemDto;
import com.macjim.saleskiosk.data.api.dto.PromoListStoreDto;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;
import com.macjim.saleskiosk.ui.settings.SettingsRules;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Pure promo-list merge and sort rules. No Room and no network. */
public final class PromoSync {

    public static final int MAX_CODE_LEN = 20;
    public static final String HEAD = "HEAD";
    public static final String MEMBER = "MEMBER";

    public static final class ManualProblem {
        public static final String EMPTY = "empty";
        public static final String LENGTH = "length";
        public static final String DUPLICATE = "duplicate";
        public static final String CAP = "cap";
        public static final String ROLE = "role";
    }

    private PromoSync() {
    }

    /** HEAD first, then MEMBER/other, then promo_name (case-insensitive). */
    public static List<PromoListItemDto> sortServer(List<PromoListItemDto> items) {
        List<PromoListItemDto> copy = new ArrayList<>();
        if (items != null) {
            for (PromoListItemDto item : items) {
                if (item != null) {
                    copy.add(item);
                }
            }
        }
        Collections.sort(copy, Comparator
                .comparingInt((PromoListItemDto item) -> roleRank(item.promoPosition))
                .thenComparing(item -> nameKey(item.promoName), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(item -> codeKey(item.promoCode), String.CASE_INSENSITIVE_ORDER));
        return copy;
    }

    public static List<PromoEntity> mapSorted(List<PromoListItemDto> sorted) {
        List<PromoEntity> rows = new ArrayList<>();
        int order = 1;
        for (PromoListItemDto item : sorted) {
            PromoEntity row = new PromoEntity();
            row.promoCode = codeKey(item.promoCode);
            row.displayName = nameKey(item.promoName);
            row.fullName = row.displayName;
            row.role = normalizeRole(item.promoPosition);
            row.active = true;
            row.sortOrder = order++;
            row.localOnly = false;
            rows.add(row);
        }
        return rows;
    }

    /**
     * Picks the store block whose {@code promo_assigned} matches {@code storeCode}
     * (case-insensitive). Null when none match.
     */
    public static List<PromoListItemDto> forStore(List<PromoListStoreDto> stores, String storeCode) {
        if (stores == null || storeCode == null || storeCode.trim().isEmpty()) {
            return null;
        }
        String wanted = storeCode.trim();
        for (PromoListStoreDto store : stores) {
            if (store == null || store.promoAssigned == null) {
                continue;
            }
            if (wanted.equalsIgnoreCase(store.promoAssigned.trim())) {
                return store.promos == null ? Collections.emptyList() : store.promos;
            }
        }
        return null;
    }

    /**
     * Server rows win for matching codes. Local-only rows stay.
     * Server rows that disappear are removed unless they have sales lines (then kept).
     */
    public static List<PromoEntity> merge(List<PromoEntity> existing, List<PromoEntity> fromServer,
                                          Set<String> codesWithLines) {
        Map<String, PromoEntity> byCode = new HashMap<>();
        if (existing != null) {
            for (PromoEntity row : existing) {
                if (row != null && row.promoCode != null && !row.promoCode.isEmpty()) {
                    byCode.put(row.promoCode, copy(row));
                }
            }
        }
        Set<String> serverCodes = new HashSet<>();
        if (fromServer != null) {
            for (PromoEntity server : fromServer) {
                if (server == null || server.promoCode == null || server.promoCode.isEmpty()) {
                    continue;
                }
                serverCodes.add(server.promoCode);
                PromoEntity current = byCode.get(server.promoCode);
                if (current != null && current.localOnly) {
                    // Keep manual override fields but refresh role/name from server when codes collide.
                    current.displayName = server.displayName;
                    current.fullName = server.fullName;
                    current.role = server.role;
                    current.sortOrder = server.sortOrder;
                    current.active = true;
                    current.localOnly = false;
                } else {
                    byCode.put(server.promoCode, copy(server));
                }
            }
        }
        Set<String> keepLines = codesWithLines == null ? Collections.emptySet() : codesWithLines;
        List<String> remove = new ArrayList<>();
        for (Map.Entry<String, PromoEntity> entry : byCode.entrySet()) {
            PromoEntity row = entry.getValue();
            if (row.localOnly) {
                continue;
            }
            if (serverCodes.contains(row.promoCode)) {
                continue;
            }
            if (keepLines.contains(row.promoCode)) {
                row.active = true;
                continue;
            }
            remove.add(row.promoCode);
        }
        for (String code : remove) {
            byCode.remove(code);
        }
        List<PromoEntity> result = new ArrayList<>(byCode.values());
        Collections.sort(result, Comparator
                .comparingInt((PromoEntity row) -> roleRank(row.role))
                .thenComparing(row -> nameKey(row.displayName), String.CASE_INSENSITIVE_ORDER)
                .thenComparing(row -> codeKey(row.promoCode), String.CASE_INSENSITIVE_ORDER));
        int order = 1;
        for (PromoEntity row : result) {
            row.sortOrder = order++;
        }
        return result;
    }

    /** Null when the manual promo can be saved. */
    public static String manualProblem(String code, String name, String role, boolean creating,
                                       Set<String> existingCodes, int activeCount, boolean wasActive) {
        if (code == null || code.trim().isEmpty() || name == null || name.trim().isEmpty()) {
            return ManualProblem.EMPTY;
        }
        String trimmedCode = code.trim();
        if (trimmedCode.length() > MAX_CODE_LEN) {
            return ManualProblem.LENGTH;
        }
        String normalizedRole = normalizeRole(role);
        if (!HEAD.equals(normalizedRole) && !MEMBER.equals(normalizedRole)) {
            return ManualProblem.ROLE;
        }
        if (creating && existingCodes != null && existingCodes.contains(trimmedCode)) {
            return ManualProblem.DUPLICATE;
        }
        if (!creating && existingCodes != null) {
            // Editing keeps the same code; duplicates of other codes are not checked here.
        }
        int projected = activeCount;
        if (creating) {
            projected += 1;
        } else if (!wasActive) {
            projected += 1;
        }
        if (projected > SettingsRules.SHOWN_PROMOS) {
            return ManualProblem.CAP;
        }
        return null;
    }

    public static boolean syncedToday(String lastSyncIsoDate, String todayIso) {
        return lastSyncIsoDate != null && todayIso != null && lastSyncIsoDate.equals(todayIso);
    }

    public static String normalizeRole(String raw) {
        if (raw == null) {
            return MEMBER;
        }
        String value = raw.trim().toUpperCase(Locale.US);
        if (HEAD.equals(value)) {
            return HEAD;
        }
        return MEMBER;
    }

    private static int roleRank(String role) {
        return HEAD.equalsIgnoreCase(role == null ? "" : role.trim()) ? 0 : 1;
    }

    private static String nameKey(String name) {
        return name == null ? "" : name.trim();
    }

    private static String codeKey(String code) {
        return code == null ? "" : code.trim();
    }

    private static PromoEntity copy(PromoEntity source) {
        PromoEntity row = new PromoEntity();
        row.promoCode = source.promoCode;
        row.displayName = source.displayName;
        row.fullName = source.fullName;
        row.role = source.role;
        row.brandCode = source.brandCode;
        row.active = source.active;
        row.sortOrder = source.sortOrder;
        row.localOnly = source.localOnly;
        return row;
    }
}
