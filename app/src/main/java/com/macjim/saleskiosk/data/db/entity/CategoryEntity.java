package com.macjim.saleskiosk.data.db.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "category")
public class CategoryEntity {

    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "category_code")
    public String categoryCode = "";

    @NonNull
    public String name = "";

    @ColumnInfo(name = "sort_order")
    public int sortOrder;
}
