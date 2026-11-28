package com.macjim.saleskiosk.data.db.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "brand")
public class BrandEntity {

    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "brand_code")
    public String brandCode = "";

    @NonNull
    public String name = "";
}
