package com.macjim.saleskiosk.data.db.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "promo")
public class PromoEntity {

    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "promo_code")
    public String promoCode = "";

    @NonNull
    @ColumnInfo(name = "display_name")
    public String displayName = "";

    @NonNull
    @ColumnInfo(name = "full_name")
    public String fullName = "";

    @NonNull
    @ColumnInfo(name = "role")
    public String role = "MEMBER";

    @ColumnInfo(name = "brand_code")
    public String brandCode;

    public boolean active = true;

    @ColumnInfo(name = "sort_order")
    public int sortOrder;

    @ColumnInfo(name = "local_only")
    public boolean localOnly;
}
