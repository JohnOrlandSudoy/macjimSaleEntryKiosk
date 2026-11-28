package com.macjim.saleskiosk.data.db.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "photo_import_row", indices = {@Index("import_id")})
public class PhotoImportRowEntity {

    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "row_id")
    public long rowId;

    @NonNull
    @ColumnInfo(name = "import_id")
    public String importId = "";

    @ColumnInfo(name = "proposed_barcode")
    public String proposedBarcode;

    @ColumnInfo(name = "proposed_stock_no")
    public String proposedStockNo;

    @ColumnInfo(name = "proposed_category")
    public String proposedCategory;

    @ColumnInfo(name = "proposed_qty")
    public int proposedQty;

    @ColumnInfo(name = "proposed_price_c")
    public Long proposedPriceCents;

    @ColumnInfo(name = "proposed_profile")
    public String proposedProfile;

    @ColumnInfo(name = "user_edited")
    public boolean userEdited;

    public Double confidence;

    /** STICKER or HANDWRITTEN. */
    @ColumnInfo(name = "qty_source")
    public String qtySource;
}
