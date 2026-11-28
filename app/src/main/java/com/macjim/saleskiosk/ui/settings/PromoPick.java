package com.macjim.saleskiosk.ui.settings;

import com.macjim.saleskiosk.core.Limits;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;
import com.macjim.saleskiosk.data.db.entity.PromoEntity;
import com.macjim.saleskiosk.ui.dsr.DsrRules;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Which promos + Add Promo may pin, and the empty OPEN card it writes. */
public final class PromoPick {

    private PromoPick() {
    }

    public static final class DayMark {
        public final boolean pinned;
        public final boolean dayOff;
        public final int lineCount;
        public final String status;

        public DayMark(boolean pinned, boolean dayOff, int lineCount, String status) {
            this.pinned = pinned;
            this.dayOff = dayOff;
            this.lineCount = lineCount;
            this.status = status == null ? "" : status;
        }
    }

    public static final class Choice {
        public final String code;
        public final String name;
        public final String role;
        public final int sortOrder;

        public Choice(String code, String name, String role, int sortOrder) {
            this.code = code;
            this.name = name;
            this.role = role;
            this.sortOrder = sortOrder;
        }
    }

    /** Active config promos that are not already a card on this date. */
    public static List<Choice> available(List<PromoEntity> promos, Map<String, DayMark> onDate) {
        List<Choice> choices = new ArrayList<>();
        if (promos == null) {
            return choices;
        }
        for (PromoEntity promo : promos) {
            if (promo == null || !promo.active || promo.promoCode == null || promo.promoCode.isEmpty()) {
                continue;
            }
            DayMark day = onDate == null ? null : onDate.get(promo.promoCode);
            if (day != null && DsrRules.shown(day.pinned, day.dayOff, day.lineCount, day.status)) {
                continue;
            }
            choices.add(new Choice(
                    promo.promoCode,
                    promo.displayName == null ? promo.promoCode : promo.displayName,
                    promo.role == null ? "" : promo.role,
                    promo.sortOrder));
        }
        Collections.sort(choices, Comparator.comparingInt((Choice choice) -> choice.sortOrder)
                .thenComparing(choice -> choice.code));
        return choices;
    }

    public static String normalizeCode(String code) {
        return code == null ? "" : code.trim().toUpperCase(Locale.US);
    }

    /**
     * Null when a mock-flavor promo can be saved. {@code name}, {@code code}, {@code taken},
     * {@code role}, or {@code brand} otherwise.
     */
    public static String validateNew(String code, String displayName, String role, String brand,
                                     boolean brandRequired, boolean taken) {
        if (displayName == null || displayName.trim().isEmpty()) {
            return "name";
        }
        String normalized = normalizeCode(code);
        if (!normalized.matches("[A-Z0-9][A-Z0-9\\-]{0,15}")) {
            return "code";
        }
        if (taken) {
            return "taken";
        }
        if (!"HEAD".equals(role) && !"MEMBER".equals(role) && !"RELIEVER".equals(role)) {
            return "role";
        }
        if (brandRequired && (brand == null || brand.isEmpty())) {
            return "brand";
        }
        return null;
    }

    public static String dateBlock(LocalDate date, LocalDate today, int pastDays) {
        return Limits.dateEditable(date, today, pastDays) ? null : "date";
    }

    /** Pinned empty OPEN card. An existing row keeps its status and only gains the pin. */
    public static PromoDayEntity pinnedDay(PromoDayEntity existing, String date, String code, long now) {
        PromoDayEntity day = existing == null ? new PromoDayEntity() : existing;
        if (existing == null) {
            day.businessDate = date == null ? "" : date;
            day.promoCode = code == null ? "" : code;
            day.status = "OPEN";
            day.locked = false;
            day.closed = false;
            day.dayOff = false;
        }
        day.pinned = true;
        day.updatedAt = now;
        return day;
    }

    public static PromoEntity localPromo(String code, String displayName, String role, String brand,
                                         int sortOrder) {
        PromoEntity promo = new PromoEntity();
        promo.promoCode = normalizeCode(code);
        promo.displayName = displayName == null ? "" : displayName.trim();
        promo.fullName = promo.displayName;
        promo.role = role;
        promo.brandCode = brand == null || brand.isEmpty() ? null : brand;
        promo.active = true;
        promo.sortOrder = sortOrder;
        promo.localOnly = true;
        return promo;
    }
}
