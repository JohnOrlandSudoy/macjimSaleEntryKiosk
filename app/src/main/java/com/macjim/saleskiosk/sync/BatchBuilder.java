package com.macjim.saleskiosk.sync;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.macjim.saleskiosk.core.BusinessDates;
import com.macjim.saleskiosk.core.LineCalculator;
import com.macjim.saleskiosk.core.Money;
import com.macjim.saleskiosk.data.api.dto.SalesBatchBody;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Turns one day's included promos into the exact sales-batch JSON. */
public final class BatchBuilder {

    public static final String SOURCE = "barcode_kiosk";
    public static final String OCR = "ocr";
    public static final String SUBMITTED_BY = "MASTER_PIN";

    public static final class LineIn {
        public String lineId = "";
        public int seq;
        public String itemId;
        public String barcode = "";
        public String stockNo = "";
        public String itemName = "";
        public String brandCode = "";
        public String categoryCode;
        public String categoryName = "";
        public int qty;
        public Long systemPriceCents;
        public long unitPriceCents;
        public int discountPct;
        public long discountAmountCents;
        public long lineTotalCents;
        public String customerStatus = "";
        public String customerProfile = "";
        public String entryMethod = "MANUAL";
        public boolean unknownItem;
        public long createdAt;
        public long updatedAt;
    }

    public static final class PromoIn {
        public String promoCode = "";
        public int sortOrder;
        public boolean dayOff;
        public Long closedAt;
        public Long manualTotalCents;
        public Long reconCashCents;
        public Long reconCardCents;
        public final List<LineIn> lines = new ArrayList<>();
    }

    public static final class Input {
        public String idempotencyKey = "";
        public String storeCode = "";
        public String businessDate = "";
        public String weekKey = "";
        public String deviceId = "";
        public String appVersion = "";
        public String cashierId = "";
        public long submittedAt;
        public int configVersion;
        public final List<PromoIn> promos = new ArrayList<>();
    }

    public static final class Fix {
        public final String lineId;
        public final long discountCents;
        public final long lineCents;

        public Fix(String lineId, long discountCents, long lineCents) {
            this.lineId = lineId;
            this.discountCents = discountCents;
            this.lineCents = lineCents;
        }
    }

    public static final class Built {
        public final String json;
        public final String sha256;
        public final List<Fix> fixes;
        public final int unknownItems;
        public final int lineCount;
        public final long netCents;
        public final long cashCents;
        public final long cardCents;
        public final int qty;

        Built(String json, String sha256, List<Fix> fixes, int unknownItems, int lineCount,
              long netCents, long cashCents, long cardCents, int qty) {
            this.json = json;
            this.sha256 = sha256;
            this.fixes = fixes;
            this.unknownItems = unknownItems;
            this.lineCount = lineCount;
            this.netCents = netCents;
            this.cashCents = cashCents;
            this.cardCents = cardCents;
            this.qty = qty;
        }
    }

    private static final Gson GSON = new GsonBuilder().serializeNulls().create();

    private BatchBuilder() {
    }

    public static Built build(Input input) {
        SalesBatchBody body = new SalesBatchBody();
        body.idempotencyKey = input.idempotencyKey;
        body.storeCode = input.storeCode;
        body.businessDate = input.businessDate;
        body.weekKey = input.weekKey;
        body.deviceId = input.deviceId;
        body.appVersion = input.appVersion;
        body.source = SOURCE;
        body.cashierId = input.cashierId;
        body.submittedAt = BusinessDates.isoOffset(input.submittedAt);
        body.submittedBy = SUBMITTED_BY;
        body.configVersion = input.configVersion;
        List<PromoIn> promos = new ArrayList<>(input.promos);
        Collections.sort(promos, (left, right) -> {
            int order = Integer.compare(left.sortOrder, right.sortOrder);
            if (order != 0) {
                return order;
            }
            return left.promoCode.compareTo(right.promoCode);
        });
        body.promos = new ArrayList<>();
        List<Fix> fixes = new ArrayList<>();
        int unknown = 0;
        int lines = 0;
        long net = 0L;
        long cash = 0L;
        long card = 0L;
        int qty = 0;
        for (PromoIn promo : promos) {
            SalesBatchBody.Promo out = new SalesBatchBody.Promo();
            out.promoCode = promo.promoCode;
            out.dayOff = promo.dayOff;
            out.closedAt = promo.closedAt == null ? null : BusinessDates.isoOffset(promo.closedAt);
            out.manualTotal = promo.manualTotalCents == null ? null : Money.toApi(promo.manualTotalCents);
            out.lines = new ArrayList<>();
            long gross = 0L;
            long discount = 0L;
            long promoNet = 0L;
            int promoQty = 0;
            if (!promo.dayOff) {
                List<LineIn> ordered = new ArrayList<>(promo.lines);
                Collections.sort(ordered, (left, right) -> Integer.compare(left.seq, right.seq));
                for (LineIn line : ordered) {
                    LineCalculator.Amounts amounts = LineCalculator.line(
                            line.unitPriceCents, line.qty, line.discountPct);
                    if (amounts.discountCents != line.discountAmountCents
                            || amounts.netCents != line.lineTotalCents) {
                        fixes.add(new Fix(line.lineId, amounts.discountCents, amounts.netCents));
                    }
                    if (line.unknownItem) {
                        unknown++;
                    }
                    gross += amounts.grossCents;
                    discount += amounts.discountCents;
                    promoNet += amounts.netCents;
                    promoQty += line.qty;
                    out.lines.add(toLine(line, amounts));
                }
            }
            long reconCash = promo.reconCashCents == null ? 0L : promo.reconCashCents;
            long reconCard = promo.reconCardCents == null ? 0L : promo.reconCardCents;
            out.lineCount = out.lines.size();
            out.qtyTotal = promoQty;
            out.grossTotal = Money.toApi(gross);
            out.discountTotal = Money.toApi(discount);
            out.netTotal = Money.toApi(promoNet);
            out.recon = new SalesBatchBody.Recon();
            out.recon.total = Money.toApi(promoNet);
            out.recon.cash = Money.toApi(reconCash);
            out.recon.card = Money.toApi(reconCard);
            body.promos.add(out);
            lines += out.lineCount;
            net += promoNet;
            cash += reconCash;
            card += reconCard;
            qty += promoQty;
        }
        body.batchTotals = new SalesBatchBody.Totals();
        body.batchTotals.qtyTotal = qty;
        body.batchTotals.netTotal = Money.toApi(net);
        body.batchTotals.cash = Money.toApi(cash);
        body.batchTotals.card = Money.toApi(card);
        String json = GSON.toJson(body);
        return new Built(json, sha256(json), fixes, unknown, lines, net, cash, card, qty);
    }

    public static String lineSource(String entryMethod) {
        if ("DSR_PHOTO".equals(entryMethod) || "HANDWRITTEN_PHOTO".equals(entryMethod)) {
            return OCR;
        }
        return SOURCE;
    }

    private static SalesBatchBody.Line toLine(LineIn line, LineCalculator.Amounts amounts) {
        SalesBatchBody.Line out = new SalesBatchBody.Line();
        out.lineId = line.lineId;
        out.seq = line.seq;
        out.itemId = line.itemId;
        out.barcode = line.barcode;
        out.stockNo = line.stockNo;
        out.itemName = line.itemName;
        out.brandCode = line.brandCode;
        out.categoryCode = line.categoryCode;
        out.categoryName = line.categoryName;
        out.qty = line.qty;
        out.systemPrice = line.systemPriceCents == null ? null : Money.toApi(line.systemPriceCents);
        out.unitPrice = Money.toApi(line.unitPriceCents);
        out.discountPct = line.discountPct;
        out.discountAmount = Money.toApi(amounts.discountCents);
        out.lineTotal = Money.toApi(amounts.netCents);
        out.customerStatus = line.customerStatus;
        out.customerProfile = line.customerProfile == null ? "" : line.customerProfile;
        out.entryMethod = line.entryMethod;
        out.source = lineSource(line.entryMethod);
        out.unknownItem = line.unknownItem;
        out.createdAt = BusinessDates.isoOffset(line.createdAt);
        out.updatedAt = BusinessDates.isoOffset(line.updatedAt);
        return out;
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
