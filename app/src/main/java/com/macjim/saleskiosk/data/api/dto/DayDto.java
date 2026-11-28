package com.macjim.saleskiosk.data.api.dto;

import com.google.gson.annotations.SerializedName;

import java.util.List;

public class DayDto {
    @SerializedName("business_date")
    public String businessDate;
    @SerializedName("day_status")
    public String dayStatus;
    @SerializedName("portal_amount")
    public String portalAmount;
    @SerializedName("portal_qty")
    public Integer portalQty;
    @SerializedName("kiosk_amount")
    public String kioskAmount;
    @SerializedName("kiosk_qty")
    public Integer kioskQty;
    @SerializedName("batch_id")
    public String batchId;
    public List<Promo> promos;

    public static class Promo {
        @SerializedName("promo_code")
        public String promoCode;
        public String status;
        public boolean locked;
        @SerializedName("server_total")
        public String serverTotal;
        @SerializedName("server_qty")
        public Integer serverQty;
        @SerializedName("sent_at")
        public String sentAt;
    }
}
