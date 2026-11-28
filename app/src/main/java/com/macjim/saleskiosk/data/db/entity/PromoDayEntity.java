package com.macjim.saleskiosk.data.db.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;

@Entity(tableName = "promo_day", primaryKeys = {"business_date", "promo_code"})
public class PromoDayEntity {

    @NonNull
    @ColumnInfo(name = "business_date")
    public String businessDate = "";

    @NonNull
    @ColumnInfo(name = "promo_code")
    public String promoCode = "";

    @NonNull
    public String status = "OPEN";

    public boolean closed;

    @ColumnInfo(name = "closed_at")
    public Long closedAt;

    @ColumnInfo(name = "day_off")
    public boolean dayOff;

    @ColumnInfo(name = "manual_total_c")
    public Long manualTotalCents;

    @ColumnInfo(name = "recon_cash_c")
    public Long reconCashCents;

    @ColumnInfo(name = "recon_card_c")
    public Long reconCardCents;

    @ColumnInfo(name = "recon_saved_at")
    public Long reconSavedAt;

    public boolean locked;

    @ColumnInfo(name = "batch_id")
    public String batchId;

    @ColumnInfo(name = "outbox_id")
    public String outboxId;

    @ColumnInfo(name = "sent_at")
    public Long sentAt;

    @ColumnInfo(name = "server_total_c")
    public Long serverTotalCents;

    @ColumnInfo(name = "server_qty")
    public Integer serverQty;

    public boolean pinned;

    @ColumnInfo(name = "updated_at")
    public long updatedAt;
}
