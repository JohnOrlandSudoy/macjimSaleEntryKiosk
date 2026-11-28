package com.macjim.saleskiosk.data.api.dto;

import com.google.gson.annotations.SerializedName;

import java.util.List;

public class StoreConfigResponse {
    @SerializedName("config_version")
    public int configVersion;
    public Store store;
    public List<Brand> brands;
    public List<Category> categories;
    public List<Cashier> cashiers;
    public List<Promo> promos;
    @SerializedName("discount_options")
    public List<Integer> discountOptions;
    public Limits limits;
    @SerializedName("pin_policy")
    public PinPolicy pinPolicy;

    public static class Store {
        @SerializedName("store_code")
        public String storeCode;
        @SerializedName("store_name")
        public String storeName;
        @SerializedName("store_location")
        public String storeLocation;
        @SerializedName("business_timezone")
        public String businessTimezone;
    }

    public static class Brand {
        @SerializedName("brand_code")
        public String brandCode;
        public String name;
    }

    public static class Category {
        @SerializedName("category_code")
        public String categoryCode;
        public String name;
    }

    public static class Cashier {
        @SerializedName("cashier_id")
        public String cashierId;
        public String name;
        public boolean active;
    }

    public static class Promo {
        @SerializedName("promo_code")
        public String promoCode;
        @SerializedName("display_name")
        public String displayName;
        @SerializedName("full_name")
        public String fullName;
        public String role;
        @SerializedName("brand_code")
        public String brandCode;
        public boolean active;
        @SerializedName("sort_order")
        public int sortOrder;
    }

    public static class Limits {
        @SerializedName("max_promos")
        public int maxPromos;
        @SerializedName("max_lines_per_promo_day")
        public int maxLinesPerPromoDay;
        @SerializedName("max_open_entries")
        public int maxOpenEntries;
        @SerializedName("editable_past_days")
        public int editablePastDays;
    }

    public static class PinPolicy {
        public String mode;
        @SerializedName("system_pin")
        public PinHash systemPin;
        @SerializedName("master_pin")
        public PinHash masterPin;
    }

    public static class PinHash {
        public String algorithm;
        public int iterations;
        @SerializedName("salt_b64")
        public String saltB64;
        @SerializedName("hash_b64")
        public String hashB64;
    }
}
