package com.macjim.saleskiosk.data.api.dto;

import com.google.gson.annotations.SerializedName;

import java.util.List;

public final class ValidateSalesRequest {

    @SerializedName("sales_date")
    public String salesDate;

    @SerializedName("store_code")
    public String storeCode;

    public List<ValidateSalesItemRequest> items;
}