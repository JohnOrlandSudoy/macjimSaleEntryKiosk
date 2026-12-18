package com.macjim.saleskiosk.sync;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.macjim.saleskiosk.core.Money;
import com.macjim.saleskiosk.data.api.BigDecimalMoneyAdapter;
import com.macjim.saleskiosk.data.api.dto.ValidateSalesItemRequest;
import com.macjim.saleskiosk.data.api.dto.ValidateSalesRequest;
import com.macjim.saleskiosk.data.db.entity.SaleLineEntity;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** One store-day validate-sales JSON (allowed fields only). */
public final class DayBatchBuilder {

    public static final class Built {
        public final ValidateSalesRequest request;
        public final String json;
        public final String sha256;
        public final int lineCount;
        public final long netCents;

        Built(ValidateSalesRequest request, String json, String sha256, int lineCount, long netCents) {
            this.request = request;
            this.json = json;
            this.sha256 = sha256;
            this.lineCount = lineCount;
            this.netCents = netCents;
        }
    }

    private static final Gson GSON = new GsonBuilder()
            .registerTypeAdapter(BigDecimal.class, new BigDecimalMoneyAdapter())
            .create();

    private DayBatchBuilder() {
    }

    public static Built build(String storeCode, String salesDate, List<SaleLineEntity> lines) {
        ValidateSalesRequest request = new ValidateSalesRequest();
        request.salesDate = salesDate;
        request.storeCode = storeCode == null ? "" : storeCode;
        List<SaleLineEntity> ordered = new ArrayList<>();
        if (lines != null) {
            ordered.addAll(lines);
        }
        Collections.sort(ordered, Comparator
                .comparing((SaleLineEntity l) -> l.promoCode == null ? "" : l.promoCode)
                .thenComparingInt(l -> l.seq));
        request.items = new ArrayList<>();
        long net = 0L;
        for (SaleLineEntity line : ordered) {
            ValidateSalesItemRequest item = new ValidateSalesItemRequest();
            item.promoCode = line.promoCode;
            item.barcodeNo = line.barcode == null ? "" : line.barcode;
            item.manualPrice = Money.fromCentavos(line.unitPriceCents);
            item.qty = 1;
            item.discPct = line.discountPct;
            request.items.add(item);
            net += line.lineTotalCents;
        }
        String json = GSON.toJson(request);
        return new Built(request, json, sha256(json), request.items.size(), net);
    }

    static String sha256(String json) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(json.getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                out.append(String.format("%02x", b));
            }
            return out.toString();
        } catch (Exception e) {
            return "";
        }
    }
}