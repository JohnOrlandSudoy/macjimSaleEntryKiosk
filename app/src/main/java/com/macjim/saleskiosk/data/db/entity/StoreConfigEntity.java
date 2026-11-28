package com.macjim.saleskiosk.data.db.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "store_config")
public class StoreConfigEntity {

    @PrimaryKey
    public int id = 1;

    @NonNull
    @ColumnInfo(name = "store_code")
    public String storeCode = "";

    @NonNull
    @ColumnInfo(name = "store_name")
    public String storeName = "";

    @NonNull
    @ColumnInfo(name = "store_location")
    public String storeLocation = "";

    @NonNull
    @ColumnInfo(name = "business_timezone")
    public String businessTimezone = "Asia/Manila";

    @ColumnInfo(name = "config_version")
    public int configVersion;

    @NonNull
    @ColumnInfo(name = "discount_options")
    public String discountOptions = "0,10,20";

    @ColumnInfo(name = "max_promos")
    public int maxPromos = 8;

    @ColumnInfo(name = "max_lines_per_promo_day")
    public int maxLinesPerPromoDay = 64;

    @ColumnInfo(name = "max_open_entries")
    public int maxOpenEntries = 40;

    @ColumnInfo(name = "editable_past_days")
    public int editablePastDays = 7;

    @NonNull
    @ColumnInfo(name = "pin_mode")
    public String pinMode = "LOCAL";

    @ColumnInfo(name = "etag")
    public String etag;

    @ColumnInfo(name = "updated_at")
    public long updatedAt;
}
