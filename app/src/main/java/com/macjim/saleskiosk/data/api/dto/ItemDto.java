package com.macjim.saleskiosk.data.api.dto;

import com.google.gson.annotations.SerializedName;

public class ItemDto {
    @SerializedName("item_id")
    public String itemId;
    public String barcode;
    @SerializedName("stock_no")
    public String stockNo;
    public String name;
    @SerializedName("brand_code")
    public String brandCode;
    @SerializedName("category_code")
    public String categoryCode;
    @SerializedName("system_price")
    public String systemPrice;
    public boolean active;
    @SerializedName("updated_at")
    public String updatedAt;
}
