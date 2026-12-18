package com.macjim.saleskiosk.sync;

import com.google.gson.Gson;
import com.macjim.saleskiosk.core.Money;
import com.macjim.saleskiosk.data.api.ApiClient;
import com.macjim.saleskiosk.data.api.JoyErrorParser;
import com.macjim.saleskiosk.data.api.dto.ValidateSalesRequest;
import com.macjim.saleskiosk.data.api.dto.ValidateSalesResponse;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.entity.BusinessDayEntity;
import com.macjim.saleskiosk.data.db.entity.SaleLineEntity;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Maps validate-sales HTTP results and applies useful server fields to local rows. */
public final class SyncApply {

    public enum HttpKind {
        ACCEPTED,
        SUBMITTED_ELSEWHERE,
        PORTAL_LOCKED,
        VALIDATION_REJECTED,
        RETRY,
        UNKNOWN
    }

    private SyncApply() {
    }

    public static List<String> split(String promoCodes) {
        List<String> codes = new ArrayList<>();
        if (promoCodes == null || promoCodes.isEmpty()) {
            return codes;
        }
        for (String part : promoCodes.split(",")) {
            String code = part.trim();
            if (!code.isEmpty()) {
                codes.add(code);
            }
        }
        return codes;
    }

    public static String joyMessage(String rawJson) {
        return JoyErrorParser.message(rawJson);
    }

    public static HttpKind classify(int code, String message) {
        String msg = message == null ? "" : message.toLowerCase(Locale.US);
        if (code == 201 || (code >= 200 && code < 300)) {
            return HttpKind.ACCEPTED;
        }
        if (code == 409) {
            if (contains(msg, "already exist", "submit once", "already submitted")) {
                return HttpKind.SUBMITTED_ELSEWHERE;
            }
            if (contains(msg, "finalized")) {
                return HttpKind.PORTAL_LOCKED;
            }
            if (contains(msg, "being processed", "idempotency")) {
                return HttpKind.RETRY;
            }
            return HttpKind.UNKNOWN;
        }
        if (code == 400) {
            if (contains(msg, "old dsr")) {
                return HttpKind.PORTAL_LOCKED;
            }
            return HttpKind.VALIDATION_REJECTED;
        }
        if (code == 429 || code >= 500) {
            return HttpKind.RETRY;
        }
        return HttpKind.UNKNOWN;
    }

    public static String portalLockedBanner(String serverMessage) {
        if (serverMessage != null && !serverMessage.trim().isEmpty()) {
            return serverMessage.trim();
        }
        return "Changes are made in the portal";
    }

    public static String storeCode(String payloadJson) {
        ValidateSalesRequest payload = parsePayload(payloadJson);
        return payload == null || payload.storeCode == null ? "" : payload.storeCode;
    }

    public static String salesDate(String payloadJson) {
        ValidateSalesRequest payload = parsePayload(payloadJson);
        return payload == null || payload.salesDate == null ? "" : payload.salesDate;
    }

    public static List<String> promoCodesFromPayload(String payloadJson) {
        ValidateSalesRequest payload = parsePayload(payloadJson);
        Set<String> codes = new LinkedHashSet<>();
        if (payload != null && payload.items != null) {
            for (com.macjim.saleskiosk.data.api.dto.ValidateSalesItemRequest item : payload.items) {
                if (item != null && item.promoCode != null && !item.promoCode.isEmpty()) {
                    codes.add(item.promoCode);
                }
            }
        }
        return new ArrayList<>(codes);
    }

    public static void applyPortalFields(BusinessDayEntity day, ValidateSalesResponse response) {
        if (day == null || response == null) {
            return;
        }
        day.serverDayStatus = response.status;
        Long portalCents = cents(response.portalGrossAmount);
        if (portalCents != null) {
            day.portalAmountCents = portalCents;
        }
        if (response.portalQty != null) {
            day.portalQty = response.portalQty;
        }
    }

    public static void applyItemHints(AppDatabase db, String businessDate, ValidateSalesResponse response) {
        if (response == null || response.promos == null || businessDate == null) {
            return;
        }
        List<SaleLineEntity> lines = db.saleLineDao().linesForDate(businessDate);
        if (lines == null || lines.isEmpty()) {
            return;
        }
        for (ValidateSalesResponse.ValidateSalesPromoResponse promo : response.promos) {
            if (promo == null || promo.items == null) {
                continue;
            }
            for (ValidateSalesResponse.ValidateSalesItemResponse item : promo.items) {
                if (item == null) {
                    continue;
                }
                SaleLineEntity local = match(lines, promo.promoCode, item.barcodeNo);
                if (local == null) {
                    continue;
                }
                boolean changed = false;
                if (item.itemId != null && !item.itemId.isEmpty()) {
                    local.itemId = item.itemId;
                    changed = true;
                }
                if (item.itemDesc != null && !item.itemDesc.isEmpty()) {
                    local.itemName = item.itemDesc;
                    changed = true;
                }
                Long system = cents(item.systemPrice);
                if (system != null) {
                    local.systemPriceCents = system;
                    changed = true;
                }
                if (changed) {
                    db.saleLineDao().update(local);
                }
                lines.remove(local);
            }
        }
    }

    private static SaleLineEntity match(List<SaleLineEntity> lines, String promoCode, String barcode) {
        if (promoCode == null || barcode == null) {
            return null;
        }
        for (SaleLineEntity line : lines) {
            if (promoCode.equals(line.promoCode) && barcode.equals(line.barcode)) {
                return line;
            }
        }
        return null;
    }

    private static boolean contains(String haystack, String... needles) {
        for (String needle : needles) {
            if (haystack.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private static ValidateSalesRequest parsePayload(String json) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            return gson().fromJson(json, ValidateSalesRequest.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Long cents(BigDecimal money) {
        if (money == null) {
            return null;
        }
        try {
            return Money.toCentavos(money);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Gson gson() {
        return ApiClient.gson();
    }
}