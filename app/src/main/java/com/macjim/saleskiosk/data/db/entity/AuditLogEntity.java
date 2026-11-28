package com.macjim.saleskiosk.data.db.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "audit_log")
public class AuditLogEntity {

    @PrimaryKey(autoGenerate = true)
    public long id;

    public long at;

    @NonNull
    public String type = "";

    @NonNull
    public String detail = "";
}
