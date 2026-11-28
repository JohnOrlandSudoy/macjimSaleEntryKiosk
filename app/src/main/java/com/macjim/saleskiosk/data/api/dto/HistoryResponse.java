package com.macjim.saleskiosk.data.api.dto;

import com.google.gson.annotations.SerializedName;

import java.util.List;

public class HistoryResponse {
    @SerializedName("store_code")
    public String storeCode;
    @SerializedName("week_key")
    public String weekKey;
    @SerializedName("week_start")
    public String weekStart;
    @SerializedName("week_end")
    public String weekEnd;
    @SerializedName("week_totals")
    public Totals weekTotals;
    public List<Day> days;
    public boolean cleared;

    public static class Totals {
        @SerializedName("qty_total")
        public int qtyTotal;
        @SerializedName("net_total")
        public String netTotal;
        public String cash;
        public String card;
    }

    public static class Day {
        @SerializedName("business_date")
        public String businessDate;
        @SerializedName("qty_total")
        public int qtyTotal;
        @SerializedName("net_total")
        public String netTotal;
        public String cash;
        public String card;
        @SerializedName("day_status")
        public String dayStatus;
        public List<Promo> promos;
    }

    public static class Promo {
        @SerializedName("promo_code")
        public String promoCode;
        public String status;
        @SerializedName("net_total")
        public String netTotal;
        public int qty;
        @SerializedName("day_off")
        public boolean dayOff;
    }
}
