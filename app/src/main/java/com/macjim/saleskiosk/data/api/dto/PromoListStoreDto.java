package com.macjim.saleskiosk.data.api.dto;

import com.google.gson.annotations.SerializedName;

import java.util.List;

public final class PromoListStoreDto {

    @SerializedName("promo_assigned")
    public String promoAssigned;

    public List<PromoListItemDto> promos;
}