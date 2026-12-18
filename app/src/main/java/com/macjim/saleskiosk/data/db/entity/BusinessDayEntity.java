package com.macjim.saleskiosk.data.db.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "business_day")
public class BusinessDayEntity {

    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "business_date")
    public String businessDate = "";

    @NonNull
    @ColumnInfo(name = "week_key")
    public String weekKey = "";

    @ColumnInfo(name = "cashier_id")
    public String cashierId;

    @ColumnInfo(name = "server_day_status")
    public String serverDayStatus;

    @ColumnInfo(name = "portal_amount_c")
    public Long portalAmountCents;

    @ColumnInfo(name = "portal_qty")
    public Integer portalQty;

    @ColumnInfo(name = "server_kiosk_amount_c")
    public Long serverKioskAmountCents;

    @ColumnInfo(name = "server_kiosk_qty")
    public Integer serverKioskQty;

    @ColumnInfo(name = "batch_id")
    public String batchId;

    @ColumnInfo(name = "status_fetched_at")
    public Long statusFetchedAt;

    @ColumnInfo(name = "kiosk_submit_status")
    public String kioskSubmitStatus;

    @ColumnInfo(name = "submit_error")
    public String submitError;

    public boolean archived;
}
