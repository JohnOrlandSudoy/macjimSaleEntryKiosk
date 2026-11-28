package com.macjim.saleskiosk.data.db.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        tableName = "sale_line",
        indices = {
                @Index("business_date"),
                @Index("promo_code")
        }
)
public class SaleLineEntity {

    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "line_id")
    public String lineId = "";

    @NonNull
    @ColumnInfo(name = "business_date")
    public String businessDate = "";

    @NonNull
    @ColumnInfo(name = "promo_code")
    public String promoCode = "";

    public int seq;

    @ColumnInfo(name = "item_id")
    public String itemId;

    @NonNull
    public String barcode = "";

    @NonNull
    @ColumnInfo(name = "stock_no")
    public String stockNo = "";

    @NonNull
    @ColumnInfo(name = "item_name")
    public String itemName = "";

    @NonNull
    @ColumnInfo(name = "brand_code")
    public String brandCode = "";

    @ColumnInfo(name = "category_code")
    public String categoryCode;

    @NonNull
    @ColumnInfo(name = "category_name")
    public String categoryName = "";

    public int qty = 1;

    @ColumnInfo(name = "system_price_c")
    public Long systemPriceCents;

    @ColumnInfo(name = "unit_price_c")
    public long unitPriceCents;

    @ColumnInfo(name = "discount_pct")
    public int discountPct;

    @ColumnInfo(name = "discount_amount_c")
    public long discountAmountCents;

    @ColumnInfo(name = "line_total_c")
    public long lineTotalCents;

    @NonNull
    @ColumnInfo(name = "customer_status")
    public String customerStatus = "";

    @NonNull
    @ColumnInfo(name = "customer_profile")
    public String customerProfile = "";

    @NonNull
    @ColumnInfo(name = "entry_method")
    public String entryMethod = "MANUAL";

    @NonNull
    public String source = "barcode_kiosk";

    @ColumnInfo(name = "unknown_item")
    public boolean unknownItem;

    @ColumnInfo(name = "photo_import_id")
    public String photoImportId;

    @ColumnInfo(name = "created_at")
    public long createdAt;

    @ColumnInfo(name = "updated_at")
    public long updatedAt;
}
