package com.macjim.saleskiosk.data.api.dto;

import com.google.gson.annotations.SerializedName;

import java.math.BigDecimal;
import java.util.List;

/**
 * Flexible parse of store-promo-sales; extra JSON keys are ignored.
 * disc_pct is a string in this endpoint (unlike validate-sales).
 */
public final class StorePromoSalesResponse {

    @SerializedName("store_code")
    public String storeCode;

    public List<StorePromoSalesDateDto> dates;

    public List<StorePromoSalesPromoDto> promos;

    public static final class StorePromoSalesDateDto {

        public String date;
        public List<StorePromoSalesPromoDto> promos;
    }

    public static final class StorePromoSalesPromoDto {

        @SerializedName("promo_code")
        public String promoCode;

        public List<StorePromoSalesItemDto> items;
    }

    public static final class StorePromoSalesItemDto {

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

        @SerializedName("disc_pct")
        public String discPct;

        @SerializedName("customer_info")
        public String customerInfo;

        @SerializedName("system_price")
        public BigDecimal systemPrice;
    }
}