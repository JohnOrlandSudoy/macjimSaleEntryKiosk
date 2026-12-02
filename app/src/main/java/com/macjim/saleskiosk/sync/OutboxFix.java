package com.macjim.saleskiosk.sync;

import com.macjim.saleskiosk.core.StatusMachine;
import com.macjim.saleskiosk.data.api.ApiClient;
import com.macjim.saleskiosk.data.api.dto.ApiErrorResponse;
import com.macjim.saleskiosk.data.api.dto.SalesBatchBody;
import com.macjim.saleskiosk.data.db.AppDatabase;
import com.macjim.saleskiosk.data.db.entity.AuditLogEntity;
import com.macjim.saleskiosk.data.db.entity.OutboxBatchEntity;
import com.macjim.saleskiosk.data.db.entity.PromoDayEntity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Deletes one failed batch and returns its promos so the next submit uses a new key. */
public final class OutboxFix {

    private static final Pattern PROMO_INDEX = Pattern.compile("promos\\[(\\d+)]");

    public static final class Plan {
        public final List<String> open = new ArrayList<>();
        public final List<String> recon = new ArrayList<>();
    }

    private OutboxFix() {
    }

    public static Plan plan(String payloadJson, String responseJson) {
        Plan plan = new Plan();
        List<String> codes = promoOrder(payloadJson);
        Set<Integer> lineIndexes = new HashSet<>();
        boolean anyLine = false;
        boolean indexed = false;
        ApiErrorResponse error = parse(responseJson);
        if (error != null && error.error != null && error.error.details != null) {
            for (ApiErrorResponse.Detail detail : error.error.details) {
                if (!lineError(detail)) {
                    continue;
                }
                anyLine = true;
                Matcher matcher = PROMO_INDEX.matcher(detail.field == null ? "" : detail.field);
                if (matcher.find()) {
                    indexed = true;
                    try {
                        lineIndexes.add(Integer.parseInt(matcher.group(1)));
                    } catch (NumberFormatException ignored) {
                        indexed = false;
                    }
                }
            }
        }
        for (int i = 0; i < codes.size(); i++) {
            boolean open = indexed ? lineIndexes.contains(i) : anyLine;
            if (open) {
                plan.open.add(codes.get(i));
            } else {
                plan.recon.add(codes.get(i));
            }
        }
        return plan;
    }

    public static boolean lineError(ApiErrorResponse.Detail detail) {
        if (detail == null || detail.code == null) {
            return false;
        }
        return "LINE_TOTAL_MISMATCH".equals(detail.code)
                || "QTY_INVALID".equals(detail.code)
                || "DAY_OFF_HAS_LINES".equals(detail.code);
    }

    /** @return false when a pending promo could not be moved. The outbox row stays. */
    public static boolean apply(AppDatabase db, OutboxBatchEntity row, long now) {
        if (row == null) {
            return false;
        }
        Plan plan = plan(row.payloadJson, row.responseJson);
        for (String code : SyncApply.split(row.promoCodes)) {
            PromoDayEntity entity = db.promoDayDao().get(row.businessDate, code);
            if (entity == null || !StatusMachine.PENDING.equals(entity.status)) {
                continue;
            }
            StatusMachine.Day day = new StatusMachine.Day();
            day.status = entity.status;
            day.locked = entity.locked;
            day.closed = entity.closed;
            day.closedAt = entity.closedAt;
            String error = StatusMachine.fix(day, plan.open.contains(code));
            if (error != null) {
                return false;
            }
            entity.status = day.status;
            entity.locked = day.locked;
            entity.closed = day.closed;
            entity.closedAt = day.closedAt;
            entity.outboxId = null;
            entity.updatedAt = now;
            db.promoDayDao().applyServer(entity);
        }
        db.outboxDao().delete(row.idempotencyKey);
        AuditLogEntity audit = new AuditLogEntity();
        audit.at = now;
        audit.type = "FIX";
        audit.detail = row.businessDate + " " + row.promoCodes;
        db.auditDao().insert(audit);
        return true;
    }

    private static List<String> promoOrder(String payloadJson) {
        List<String> codes = new ArrayList<>();
        if (payloadJson == null || payloadJson.isEmpty()) {
            return codes;
        }
        try {
            SalesBatchBody body = ApiClient.gson().fromJson(payloadJson, SalesBatchBody.class);
            if (body == null || body.promos == null) {
                return codes;
            }
            for (SalesBatchBody.Promo promo : body.promos) {
                if (promo != null && promo.promoCode != null) {
                    codes.add(promo.promoCode);
                }
            }
        } catch (RuntimeException ignored) {
            return codes;
        }
        return codes;
    }

    private static ApiErrorResponse parse(String json) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            return ApiClient.gson().fromJson(json, ApiErrorResponse.class);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
