package com.macjim.saleskiosk.data.db.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "cashier")
public class CashierEntity {

    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "cashier_id")
    public String cashierId = "";

    @NonNull
    public String name = "";

    public boolean active = true;

    @ColumnInfo(name = "local_only")
    public boolean localOnly;
}
