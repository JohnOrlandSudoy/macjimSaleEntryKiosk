package com.macjim.saleskiosk.data.api.dto;

import com.google.gson.annotations.JsonAdapter;
import com.google.gson.annotations.SerializedName;

import java.math.BigDecimal;
import java.util.List;

public final class ValidateSalesResponse {

    @SerializedName("store_code")
    public String storeCode;

    public String status;

    @SerializedName("portal_gross_amount")
    public BigDecimal portalGrossAmount;

    @SerializedName("portal_qty")
    public Integer portalQty;

    @SerializedName("for_matching_at")
    public String forMatchingAt;

    public List<ValidateSalesPromoResponse> promos;

    @SerializedName("same_store_code")
    public String sameStoreCode;

    @SerializedName("same_store_amount")
    public BigDecimal sameStoreAmount;

    @SerializedName("same_store_qty")
    public Integer sameStoreQty;

    public static final class ValidateSalesPromoResponse {

        @SerializedName("promo_code")
        public String promoCode;

        public List<ValidateSalesItemResponse> items;
    }

    public static final class ValidateSalesItemResponse {

        @SerializedName("item_id")
        public String itemId;

        @SerializedName("barcode_no")
        public String barcodeNo;

        @SerializedName("stock_no")
        public String stockNo;

        @SerializedName("item_desc")
        public String itemDesc;

        @SerializedName("manual_price")
        public BigDecimal manualPrice;

        public Integer qty;

        /** Number or string in the wild; deserializer accepts both. */
        @SerializedName("disc_pct")
        @JsonAdapter(DiscPctFlexibleDeserializer.class)
        public Double discPct;

        @SerializedName("customer_info")
        public String customerInfo;

        @SerializedName("system_price")
        public BigDecimal systemPrice;
    }
}