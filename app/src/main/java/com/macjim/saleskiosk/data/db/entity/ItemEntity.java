package com.macjim.saleskiosk.data.db.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "item",
        indices = {
                @Index("barcode"),
                @Index("stock_no"),
                @Index("name_lc")
        }
)
public class ItemEntity {

    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "item_id")
    public String itemId = "";

    @NonNull
    public String barcode = "";

    @NonNull
    @ColumnInfo(name = "stock_no")
    public String stockNo = "";

    @NonNull
    public String name = "";

    @NonNull
    @ColumnInfo(name = "name_lc")
    public String nameLc = "";

    @ColumnInfo(name = "brand_code")
    public String brandCode;

    @ColumnInfo(name = "category_code")
    public String categoryCode;

    @ColumnInfo(name = "system_price_c")
    public long systemPriceCents;

    public boolean active = true;

    @ColumnInfo(name = "updated_at")
    public long updatedAt;
}
