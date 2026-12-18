package com.macjim.saleskiosk.data.api.dto;

import com.google.gson.annotations.SerializedName;

public final class PromoListItemDto {

    @SerializedName("promo_code")
    public String promoCode;

    @SerializedName("promo_name")
    public String promoName;

    @SerializedName("promo_position")
    public String promoPosition;
}