package com.macjim.saleskiosk.data.api.dto;

import com.google.gson.annotations.SerializedName;

import java.math.BigDecimal;

/** Request line for validate-sales — only fields Joy accepts. */
public final class ValidateSalesItemRequest {

    @SerializedName("promo_code")
    public String promoCode;

    @SerializedName("barcode_no")
    public String barcodeNo;

    @SerializedName("manual_price")
    public BigDecimal manualPrice;

    public int qty;

    @SerializedName("disc_pct")
    public Integer discPct;

    @SerializedName("customer_info")
    public String customerInfo;
}