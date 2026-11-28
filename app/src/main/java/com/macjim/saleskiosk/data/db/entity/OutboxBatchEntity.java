package com.macjim.saleskiosk.data.db.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "outbox_batch")
public class OutboxBatchEntity {

    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "idempotency_key")
    public String idempotencyKey = "";

    @NonNull
    @ColumnInfo(name = "business_date")
    public String businessDate = "";

    @NonNull
    @ColumnInfo(name = "promo_codes")
    public String promoCodes = "";

    @NonNull
    @ColumnInfo(name = "payload_json")
    public String payloadJson = "";

    @NonNull
    @ColumnInfo(name = "body_sha256")
    public String bodySha256 = "";

    @NonNull
    public String state = "QUEUED";

    public int attempts;

    @ColumnInfo(name = "next_attempt_at")
    public long nextAttemptAt;

    @ColumnInfo(name = "last_http")
    public Integer lastHttp;

    @ColumnInfo(name = "last_error")
    public String lastError;

    @ColumnInfo(name = "response_json")
    public String responseJson;

    @ColumnInfo(name = "batch_id")
    public String batchId;

    @ColumnInfo(name = "created_at")
    public long createdAt;

    @ColumnInfo(name = "accepted_at")
    public Long acceptedAt;
}
