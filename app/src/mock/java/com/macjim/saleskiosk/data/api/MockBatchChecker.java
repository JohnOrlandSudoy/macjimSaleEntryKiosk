package com.macjim.saleskiosk.data.api;

import com.google.gson.Gson;
import com.macjim.saleskiosk.core.Money;
import com.macjim.saleskiosk.data.api.dto.ApiErrorResponse;
import com.macjim.saleskiosk.data.api.dto.SalesBatchBody;
import com.macjim.saleskiosk.data.api.dto.StoreConfigResponse;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

/** Same checks the server runs before it accepts a sales batch. */
final class MockBatchChecker {

    static final LocalDate SERVER_TODAY = LocalDate.parse("2026-11-25");

    final int code;
    final String body;

    private MockBatchChecker(int code, String body) {
        this.code = code;
        this.body = body;
    }

    static MockBatchChecker check(Gson gson, SalesBatchBody batch, StoreConfigResponse config, Set<String> locked) {
        if (batch == null || batch.promos == null || batch.batchTotals == null) {
            return error(gson, 400, "BAD_REQUEST", "Missing batch", null, null);
        }
        if (batch.storeCode != null && config.store != null && !batch.storeCode.equals(config.store.storeCode)) {
            return error(gson, 422, "VALIDATION_FAILED", "Store does not match", "store_code", "STORE_MISMATCH");
        }
        LocalDate date;
        try {
            date = LocalDate.parse(batch.businessDate);
        } catch (RuntimeException e) {
            return error(gson, 422, "VALIDATION_FAILED", "Date is outside the editable window",
                    "business_date", "DATE_OUT_OF_RANGE");
        }
        if (date.isBefore(SERVER_TODAY.minusDays(config.limits.editablePastDays)) || date.isAfter(SERVER_TODAY)) {
            return error(gson, 422, "VALIDATION_FAILED", "Date is outside the editable window",
                    "business_date", "DATE_OUT_OF_RANGE");
        }
        if (batch.promos.size() > config.limits.maxPromos) {
            return error(gson, 422, "VALIDATION_FAILED", "Too many promos", "promos", "LIMIT_EXCEEDED");
        }
        Set<String> promos = codes(config);
        Set<String> brands = brandCodes(config);
        Set<String> categories = categoryCodes(config);
        BigDecimal netSum = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal cashSum = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal cardSum = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        int qtySum = 0;
        for (int i = 0; i < batch.promos.size(); i++) {
            SalesBatchBody.Promo promo = batch.promos.get(i);
            String prefix = "promos[" + i + "]";
            if (!promos.contains(promo.promoCode)) {
                return error(gson, 422, "VALIDATION_FAILED", "Unknown promo", prefix + ".promo_code", "UNKNOWN_PROMO");
            }
            String lockKey = batch.storeCode + "|" + batch.businessDate + "|" + promo.promoCode;
            if (locked.contains(lockKey)) {
                return error(gson, 409, "PROMO_LOCKED", "Promo is already locked", prefix + ".promo_code", "PROMO_LOCKED");
            }
            if (promo.dayOff) {
                if (promo.lines != null && !promo.lines.isEmpty()) {
                    return error(gson, 422, "VALIDATION_FAILED", "DAY OFF cannot have lines", prefix, "DAY_OFF_HAS_LINES");
                }
                if (promo.qtyTotal != 0 || !zero(promo.grossTotal) || !zero(promo.discountTotal) || !zero(promo.netTotal)) {
                    return error(gson, 422, "VALIDATION_FAILED", "DAY OFF totals must be zero", prefix, "DAY_OFF_HAS_LINES");
                }
                if (promo.recon == null || !zero(promo.recon.total) || !zero(promo.recon.cash) || !zero(promo.recon.card)) {
                    return error(gson, 422, "VALIDATION_FAILED", "DAY OFF recon must be zero", prefix + ".recon", "DAY_OFF_HAS_LINES");
                }
                continue;
            }
            if (promo.lines == null) {
                return error(gson, 400, "BAD_REQUEST", "Missing lines", prefix + ".lines", null);
            }
            if (promo.lines.size() > config.limits.maxLinesPerPromoDay) {
                return error(gson, 422, "VALIDATION_FAILED", "Too many lines", prefix + ".lines", "LIMIT_EXCEEDED");
            }
            BigDecimal gross = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            BigDecimal discount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            BigDecimal net = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            int qty = 0;
            for (int lineIndex = 0; lineIndex < promo.lines.size(); lineIndex++) {
                SalesBatchBody.Line line = promo.lines.get(lineIndex);
                String lineField = prefix + ".lines[" + lineIndex + "]";
                if (line.qty < 1 || line.qty > 99) {
                    return error(gson, 422, "VALIDATION_FAILED", "Quantity is invalid", lineField + ".qty", "QTY_INVALID");
                }
                if (line.brandCode != null && !brands.contains(line.brandCode)) {
                    return error(gson, 422, "VALIDATION_FAILED", "Unknown brand", lineField + ".brand_code", "UNKNOWN_BRAND");
                }
                if (line.categoryCode != null && !categories.contains(line.categoryCode)) {
                    return error(gson, 422, "VALIDATION_FAILED", "Unknown category", lineField + ".category_code", "UNKNOWN_CATEGORY");
                }
                BigDecimal unit = money(line.unitPrice);
                BigDecimal statedDiscount = money(line.discountAmount);
                BigDecimal statedTotal = money(line.lineTotal);
                if (unit == null || statedDiscount == null || statedTotal == null) {
                    return error(gson, 422, "VALIDATION_FAILED", "Invalid money", lineField, "INVALID_MONEY_FORMAT");
                }
                BigDecimal lineGross = unit.multiply(BigDecimal.valueOf(line.qty)).setScale(2, RoundingMode.HALF_UP);
                BigDecimal lineDiscount = lineGross.multiply(BigDecimal.valueOf(line.discountPct))
                        .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
                BigDecimal lineNet = lineGross.subtract(lineDiscount).setScale(2, RoundingMode.HALF_UP);
                if (lineDiscount.compareTo(statedDiscount) != 0 || lineNet.compareTo(statedTotal) != 0) {
                    return error(gson, 422, "VALIDATION_FAILED", "Line total does not match",
                            lineField + ".line_total", "LINE_TOTAL_MISMATCH");
                }
                gross = gross.add(lineGross);
                discount = discount.add(lineDiscount);
                net = net.add(lineNet);
                qty += line.qty;
            }
            if (qty != promo.qtyTotal || !same(gross, promo.grossTotal) || !same(discount, promo.discountTotal)
                    || !same(net, promo.netTotal)) {
                return error(gson, 422, "VALIDATION_FAILED", "Promo totals do not match", prefix, "TOTAL_MISMATCH");
            }
            if (promo.recon == null || !same(net, promo.recon.total) || !adds(promo.recon.cash, promo.recon.card, promo.recon.total)) {
                return error(gson, 422, "VALIDATION_FAILED", "Recon does not match", prefix + ".recon", "RECON_MISMATCH");
            }
            netSum = netSum.add(net);
            cashSum = cashSum.add(money(promo.recon.cash));
            cardSum = cardSum.add(money(promo.recon.card));
            qtySum += qty;
        }
        if (qtySum != batch.batchTotals.qtyTotal || !same(netSum, batch.batchTotals.netTotal)
                || !same(cashSum, batch.batchTotals.cash) || !same(cardSum, batch.batchTotals.card)) {
            return error(gson, 422, "VALIDATION_FAILED", "Batch totals do not match", "batch_totals", "TOTAL_MISMATCH");
        }
        return new MockBatchChecker(0, null);
    }

    private static boolean zero(String raw) {
        BigDecimal value = money(raw);
        return value != null && value.signum() == 0;
    }

    private static boolean same(BigDecimal expected, String raw) {
        BigDecimal value = money(raw);
        return value != null && expected.compareTo(value) == 0;
    }

    private static boolean adds(String cash, String card, String total) {
        BigDecimal cashValue = money(cash);
        BigDecimal cardValue = money(card);
        BigDecimal totalValue = money(total);
        if (cashValue == null || cardValue == null || totalValue == null) {
            return false;
        }
        return cashValue.add(cardValue).compareTo(totalValue) == 0;
    }

    private static BigDecimal money(String raw) {
        try {
            return Money.parse(raw);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Set<String> codes(StoreConfigResponse config) {
        Set<String> codes = new HashSet<>();
        if (config.promos != null) {
            for (StoreConfigResponse.Promo promo : config.promos) {
                codes.add(promo.promoCode);
            }
        }
        return codes;
    }

    private static Set<String> brandCodes(StoreConfigResponse config) {
        Set<String> codes = new HashSet<>();
        if (config.brands != null) {
            for (StoreConfigResponse.Brand brand : config.brands) {
                codes.add(brand.brandCode);
            }
        }
        return codes;
    }

    private static Set<String> categoryCodes(StoreConfigResponse config) {
        Set<String> codes = new HashSet<>();
        if (config.categories != null) {
            for (StoreConfigResponse.Category category : config.categories) {
                codes.add(category.categoryCode);
            }
        }
        return codes;
    }

    static MockBatchChecker error(Gson gson, int http, String code, String message, String field, String detail) {
        ApiErrorResponse body = new ApiErrorResponse();
        body.error = new ApiErrorResponse.Error();
        body.error.code = code;
        body.error.message = message;
        body.error.requestId = "req_mock";
        if (detail != null) {
            ApiErrorResponse.Detail row = new ApiErrorResponse.Detail();
            row.field = field;
            row.code = detail;
            row.message = message;
            body.error.details = java.util.Collections.singletonList(row);
        }
        return new MockBatchChecker(http, gson.toJson(body));
    }
}
