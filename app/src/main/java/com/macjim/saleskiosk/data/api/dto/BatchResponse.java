package com.macjim.saleskiosk.data.api.dto;

import com.google.gson.annotations.SerializedName;

import java.util.List;

public class BatchResponse {
    @SerializedName("batch_id")
    public String batchId;
    public int revision;
    public String status;
    @SerializedName("approval_status")
    public String approvalStatus;
    @SerializedName("store_code")
    public String storeCode;
    @SerializedName("business_date")
    public String businessDate;
    @SerializedName("received_at")
    public String receivedAt;
    @SerializedName("server_totals")
    public Totals serverTotals;
    public List<Promo> promos;
    public List<Warning> warnings;

    public static class Totals {
        @SerializedName("qty_total")
        public int qtyTotal;
        @SerializedName("net_total")
        public String netTotal;
        public String cash;
        public String card;
    }

    public static class Promo {
        @SerializedName("promo_code")
        public String promoCode;
        public String status;
        public boolean locked;
        @SerializedName("server_net_total")
        public String serverNetTotal;
        @SerializedName("server_qty")
        public int serverQty;
        @SerializedName("day_off")
        public boolean dayOff;
    }

    public static class Warning {
        public String code;
        @SerializedName("line_id")
        public String lineId;
        public String message;
    }
}
