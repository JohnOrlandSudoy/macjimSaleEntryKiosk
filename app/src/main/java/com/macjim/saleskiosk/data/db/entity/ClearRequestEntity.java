package com.macjim.saleskiosk.data.db.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "clear_request")
public class ClearRequestEntity {

    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "idempotency_key")
    public String idempotencyKey = "";

    @NonNull
    @ColumnInfo(name = "week_key")
    public String weekKey = "";

    @ColumnInfo(name = "request_id")
    public String requestId;

    @NonNull
    public String status = "QUEUED";

    @NonNull
    public String reason = "";

    @ColumnInfo(name = "created_at")
    public long createdAt;

    @ColumnInfo(name = "updated_at")
    public long updatedAt;
}
