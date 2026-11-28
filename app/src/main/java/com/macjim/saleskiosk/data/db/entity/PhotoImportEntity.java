package com.macjim.saleskiosk.data.db.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** V3.1/V3.2 table, created in schema version 1 so a later migration is not required. */
@Entity(tableName = "photo_import")
public class PhotoImportEntity {

    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "import_id")
    public String importId = "";

    @NonNull
    @ColumnInfo(name = "business_date")
    public String businessDate = "";

    @NonNull
    @ColumnInfo(name = "promo_code")
    public String promoCode = "";

    @NonNull
    public String method = "";

    @NonNull
    @ColumnInfo(name = "image_path")
    public String imagePath = "";

    @NonNull
    public String state = "REVIEW";

    @ColumnInfo(name = "created_at")
    public long createdAt;
}
