package com.macjim.saleskiosk.sync;

import com.google.gson.Gson;
import com.macjim.saleskiosk.core.Money;
import com.macjim.saleskiosk.data.api.ApiClient;
import com.macjim.saleskiosk.data.api.dto.ApiErrorResponse;
import com.macjim.saleskiosk.data.api.dto.BatchResponse;
import com.macjim.saleskiosk.data.api.dto.DayDto;
import com.macjim.saleskiosk.data.api.dto.SalesBatchBody;

import java.util.ArrayList;
import java.util.List;

/** Reads a stored batch and a server body. It does not write the database. */
public final class SyncApply {

    public static final class Sent {
        public final String promoCode;
        public final Long serverTotalCents;
        public final Integer serverQty;
        public final boolean differs;

        Sent(String promoCode, Long serverTotalCents, Integer serverQty, boolean differs) {
            this.promoCode = promoCode;
            this.serverTotalCents = serverTotalCents;
            this.serverQty = serverQty;
            this.differs = differs;
        }
    }

    public static final class Lock {
        public final String promoCode;
        public final boolean serverLocked;

        Lock(String promoCode, boolean serverLocked) {
            this.promoCode = promoCode;
            this.serverLocked = serverLocked;
        }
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

    public static List<Sent> sent(String payloadJson, String promoCodes, BatchResponse response) {
        SalesBatchBody payload = parsePayload(payloadJson);
        List<Sent> rows = new ArrayList<>();
        for (String code : split(promoCodes)) {
            String phoneNet = phoneNet(payload, code);
            BatchResponse.Promo server = serverPromo(response, code);
            Long serverCents = server == null ? null : cents(server.serverNetTotal);
            Integer qty = server == null ? null : server.serverQty;
            Long phoneCents = cents(phoneNet);
            boolean differs = phoneCents != null && serverCents != null
                    && phoneCents.longValue() != serverCents.longValue();
            rows.add(new Sent(code, serverCents, qty, differs));
        }
        return rows;
    }

    public static List<Lock> locks(String promoCodes, DayDto day) {
        List<Lock> rows = new ArrayList<>();
        for (String code : split(promoCodes)) {
            DayDto.Promo promo = dayPromo(day, code);
            boolean locked = promo != null && (promo.locked
                    || "SENT".equals(promo.status) || "APPROVED".equals(promo.status));
            rows.add(new Lock(code, locked));
        }
        return rows;
    }

    public static String describe(ApiErrorResponse error) {
        if (error == null || error.error == null) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        if (error.error.code != null) {
            text.append(error.error.code);
        }
        if (error.error.message != null && !error.error.message.isEmpty()) {
            if (text.length() > 0) {
                text.append(": ");
            }
            text.append(error.error.message);
        }
        if (error.error.details != null) {
            for (ApiErrorResponse.Detail detail : error.error.details) {
                if (detail == null) {
                    continue;
                }
                text.append("\n");
                if (detail.field != null) {
                    text.append(detail.field).append(" ");
                }
                if (detail.code != null) {
                    text.append(detail.code).append(" ");
                }
                if (detail.message != null) {
                    text.append(detail.message);
                }
            }
        }
        return text.toString().trim();
    }

    public static String storeCode(String payloadJson) {
        SalesBatchBody payload = parsePayload(payloadJson);
        return payload == null || payload.storeCode == null ? "" : payload.storeCode;
    }

    public static String businessDate(String payloadJson) {
        SalesBatchBody payload = parsePayload(payloadJson);
        return payload == null || payload.businessDate == null ? "" : payload.businessDate;
    }

    private static SalesBatchBody parsePayload(String json) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            return gson().fromJson(json, SalesBatchBody.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String phoneNet(SalesBatchBody payload, String code) {
        if (payload == null || payload.promos == null) {
            return null;
        }
        for (SalesBatchBody.Promo promo : payload.promos) {
            if (promo != null && code.equals(promo.promoCode)) {
                return promo.netTotal;
            }
        }
        return null;
    }

    private static BatchResponse.Promo serverPromo(BatchResponse response, String code) {
        if (response == null || response.promos == null) {
            return null;
        }
        for (BatchResponse.Promo promo : response.promos) {
            if (promo != null && code.equals(promo.promoCode)) {
                return promo;
            }
        }
        return null;
    }

    private static DayDto.Promo dayPromo(DayDto day, String code) {
        if (day == null || day.promos == null) {
            return null;
        }
        for (DayDto.Promo promo : day.promos) {
            if (promo != null && code.equals(promo.promoCode)) {
                return promo;
            }
        }
        return null;
    }

    private static Long cents(String money) {
        if (money == null || money.isEmpty()) {
            return null;
        }
        try {
            return Money.toCentavos(Money.parse(money));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Gson gson() {
        return ApiClient.gson();
    }
}
