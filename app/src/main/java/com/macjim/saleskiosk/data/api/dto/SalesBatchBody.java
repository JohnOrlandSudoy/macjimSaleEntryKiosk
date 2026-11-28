package com.macjim.saleskiosk.data.api.dto;

import com.google.gson.annotations.SerializedName;

import java.util.List;

/** POST /sales-batches body. Money fields stay strings. */
public class SalesBatchBody {
    @SerializedName("idempotency_key")
    public String idempotencyKey;
    @SerializedName("store_code")
    public String storeCode;
    @SerializedName("business_date")
    public String businessDate;
    @SerializedName("week_key")
    public String weekKey;
    @SerializedName("device_id")
    public String deviceId;
    @SerializedName("app_version")
    public String appVersion;
    public String source;
    @SerializedName("cashier_id")
    public String cashierId;
    @SerializedName("submitted_at")
    public String submittedAt;
    @SerializedName("submitted_by")
    public String submittedBy;
    @SerializedName("config_version")
    public int configVersion;
    public List<Promo> promos;
    @SerializedName("batch_totals")
    public Totals batchTotals;

    public static class Promo {
        @SerializedName("promo_code")
        public String promoCode;
        @SerializedName("day_off")
        public boolean dayOff;
        @SerializedName("closed_at")
        public String closedAt;
        @SerializedName("line_count")
        public int lineCount;
        @SerializedName("qty_total")
        public int qtyTotal;
        @SerializedName("gross_total")
        public String grossTotal;
        @SerializedName("discount_total")
        public String discountTotal;
        @SerializedName("net_total")
        public String netTotal;
        @SerializedName("manual_total")
        public String manualTotal;
        public Recon recon;
        public List<Line> lines;
    }

    public static class Recon {
        public String total;
        public String cash;
        public String card;
    }

    public static class Line {
        @SerializedName("line_id")
        public String lineId;
        public int seq;
        @SerializedName("item_id")
        public String itemId;
        public String barcode;
        @SerializedName("stock_no")
        public String stockNo;
        @SerializedName("item_name")
        public String itemName;
        @SerializedName("brand_code")
        public String brandCode;
        @SerializedName("category_code")
        public String categoryCode;
        @SerializedName("category_name")
        public String categoryName;
        public int qty;
        @SerializedName("system_price")
        public String systemPrice;
        @SerializedName("unit_price")
        public String unitPrice;
        @SerializedName("discount_pct")
        public int discountPct;
        @SerializedName("discount_amount")
        public String discountAmount;
        @SerializedName("line_total")
        public String lineTotal;
        @SerializedName("customer_status")
        public String customerStatus;
        @SerializedName("customer_profile")
        public String customerProfile;
        @SerializedName("entry_method")
        public String entryMethod;
        public String source;
        @SerializedName("unknown_item")
        public boolean unknownItem;
        @SerializedName("created_at")
        public String createdAt;
        @SerializedName("updated_at")
        public String updatedAt;
    }

    public static class Totals {
        @SerializedName("qty_total")
        public int qtyTotal;
        @SerializedName("net_total")
        public String netTotal;
        public String cash;
        public String card;
    }
}
