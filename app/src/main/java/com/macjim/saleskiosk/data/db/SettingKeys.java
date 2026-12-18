package com.macjim.saleskiosk.data.db;

public final class SettingKeys {

    public static final String API_BASE_URL = "api_base_url";
    public static final String DEVICE_ID = "device_id";
    public static final String SYSTEM_PIN_HASH = "system_pin_hash";
    public static final String SYSTEM_PIN_SALT = "system_pin_salt";
    public static final String MASTER_PIN_HASH = "master_pin_hash";
    public static final String MASTER_PIN_SALT = "master_pin_salt";
    public static final String PIN_ITERATIONS = "pin_iterations";
    public static final String ITEMS_UPDATED_SINCE = "items_updated_since";
    public static final String LAST_SUCCESS_POST_AT = "last_success_post_at";
    public static final String LAST_PULL_AT = "last_pull_at";
    public static final String LAST_PROMO_SYNC_AT = "last_promo_sync_at";
    public static final String LAST_PROMO_SYNC_COUNT = "last_promo_sync_count";
    public static final String DIM_AFTER_SEC = "dim_after_sec";
    public static final String LOCK_AFTER_SEC = "lock_after_sec";
    public static final String ARMED_PROMO = "armed_promo";
    public static final String SCANNER_DESCRIPTOR = "scanner_descriptor";
    public static final String AUTH_REQUIRED = "auth_required";
    public static final String SALES_DATE = "sales_date";
    public static final String SALES_DATE_DAY = "sales_date_day";

    private SettingKeys() {
    }
}
